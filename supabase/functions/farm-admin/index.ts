// The Edge Function farm-admin: the management of the farms and the users (the tab "ניהול" of the desktop app).
// It holds the service_role key (Supabase gives it to the function; it is not in this file and never in an app), so first of all it checks who is
// calling: only a user in the table app_admins gets an answer. The rules and the log are in farm_admin.sql, which has to be run before.
//
// The app sends {"action": "...", ...} and gets {"ok": true, ...}, or {"error": "<code>"} with the status 4xx / 5xx. A password is never logged.
import { createClient } from "npm:@supabase/supabase-js@2";

// Supabase has no "for ever": a hundred years
const CLOSED = "876000h";

class Refused extends Error {
  code: string;
  status: number;
  constructor(code: string, status = 400) {
    super(code);
    this.code = code;
    this.status = status;
  }
}

// the short codes of farm_admin.sql are for the app; any other error of the database is not shown as it is
const CODES = new Set(["not_admin", "bad_name", "bad_kind", "bad_email", "bad_role", "need_owner", "member_exists", "member_elsewhere", "no_farm",
  "no_member", "farm_disabled", "is_admin", "last_owner"]);

type Member = { email: string; name?: string; role: string; password: string };

function createHandler(admin: any) {
  async function rpc(name: string, args: Record<string, unknown>): Promise<any> {
    const { data, error } = await admin.rpc(name, args);
    if (!error) return data;
    if (CODES.has(error.message)) throw new Refused(error.message, error.message === "not_admin" ? 403 : 400);
    console.error(name, error.code, error.message);
    // the function is not in the database: farm_admin.sql was not run
    throw new Refused(error.code === "PGRST202" ? "no_sql" : "server", 500);
  }

  function authError(error: any): Refused {
    console.error("auth", error.code, error.message);
    if (error.code === "weak_password") return new Refused("weak_password");
    if (error.code === "email_exists" || error.code === "user_already_exists") return new Refused("member_elsewhere");
    if (error.code === "email_address_invalid") return new Refused("bad_email");
    return new Refused("server", 500);
  }

  function memberOf(value: any): Member {
    const email = String(value?.email ?? "").trim().toLowerCase();
    if (!/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email)) throw new Refused("bad_email");
    const password = String(value?.password ?? "");
    if (password.length < 8) throw new Refused("weak_password");
    return { email, password, role: String(value?.role ?? ""), name: String(value?.name ?? "").trim() };
  }

  // the logins are made first, then `save` writes the farm in one transaction; when it fails, the logins that were made here are taken back.
  // a login that exists (a user who left another farm) gets the new password only after the save. returns the e-mails that did not get it
  async function withLogins(actor: string, members: Member[], save: () => Promise<any>): Promise<{ result: any; failed: string[] }> {
    if (new Set(members.map((m) => m.email)).size !== members.length) throw new Refused("member_exists");
    const found: { member: Member; id: string | null }[] = [];
    for (const member of members) {
      const user = await rpc("admin_find_user", { p_actor: actor, p_email: member.email });
      if (user.farm_id) throw new Refused("member_elsewhere");
      if (user.is_admin) throw new Refused("is_admin");
      found.push({ member, id: user.user_id });
    }
    const made: string[] = [];
    let result: any;
    try {
      for (const { member, id } of found) {
        if (id) continue;
        const { data, error } = await admin.auth.admin.createUser({
          email: member.email, password: member.password, email_confirm: true, user_metadata: { full_name: member.name },
        });
        if (error) throw authError(error);
        made.push(data.user.id);
      }
      result = await save();
    } catch (e) {
      for (const id of made) {
        const { error } = await admin.auth.admin.deleteUser(id);
        if (error) console.error("a login was left without a farm", id, error.message);
      }
      throw e;
    }
    const failed: string[] = [];
    for (const { member, id } of found) {
      if (!id) continue;
      const { error } = await admin.auth.admin.updateUserById(id, { password: member.password, ban_duration: "none" });
      if (error) failed.push(member.email);
    }
    return { result, failed };
  }

  async function run(actor: string, body: any): Promise<Record<string, unknown>> {
    const farm = { p_actor: actor, p_ranch: body.farm };
    switch (body.action) {
      case "overview":
        return { farms: await rpc("admin_overview", { p_actor: actor }) };
      case "herd":
        return { animals: await rpc("admin_herd", farm) };
      case "log":
        return { log: await rpc("admin_read_log", { p_actor: actor, p_ranch: body.farm ?? null }) };
      case "create_farm": {
        const members: Member[] = (Array.isArray(body.members) ? body.members : []).map(memberOf);
        if (!members.some((m) => m.role === "owner")) throw new Refused("need_owner");
        const { result, failed } = await withLogins(actor, members, () =>
          rpc("admin_create_farm", {
            p_actor: actor, p_name: body.name, p_kind: body.kind,
            p_members: members.map((m) => ({ email: m.email, name: m.name, role: m.role })),
          }));
        return { farm: result, failed };
      }
      case "add_member": {
        const m = memberOf(body.member);
        const { failed } = await withLogins(actor, [m], () =>
          rpc("admin_add_member", { ...farm, p_member: { email: m.email, name: m.name, role: m.role } }));
        return { failed };
      }
      case "update_farm":
        await rpc("admin_update_farm", { ...farm, p_name: body.name, p_kind: body.kind });
        return {};
      case "set_role":
        await rpc("admin_set_role", { ...farm, p_email: body.email, p_role: body.role });
        return {};
      case "remove_member":
        await rpc("admin_remove_member", { ...farm, p_email: body.email });
        return {};
      case "reset_password": {
        const m = memberOf({ email: body.email, password: body.password });
        const user = await rpc("admin_find_user", { p_actor: actor, p_email: m.email });
        if (!user.farm_id || user.farm_id !== body.farm) throw new Refused("no_member");
        if (user.is_admin) throw new Refused("is_admin");
        // a user of the farm without a login (a farm of the old data) gets one
        const { error } = user.user_id
          ? await admin.auth.admin.updateUserById(user.user_id, { password: m.password })
          : await admin.auth.admin.createUser({ email: m.email, password: m.password, email_confirm: true });
        if (error) throw authError(error);
        await rpc("admin_write_log", { ...farm, p_action: "password_reset", p_details: { email: m.email } });
        return {};
      }
      case "set_disabled": {
        const users = await rpc("admin_set_disabled", { ...farm, p_disabled: body.disabled === true });
        const failed: string[] = [];
        for (const user of users) {
          const { error } = await admin.auth.admin.updateUserById(user.user_id, { ban_duration: body.disabled === true ? CLOSED : "none" });
          if (error) failed.push(user.email);
        }
        return { failed };
      }
      default:
        throw new Refused("bad_action");
    }
  }

  return async (req: Request): Promise<Response> => {
    const answer = (status: number, value: unknown) =>
      new Response(JSON.stringify(value), { status, headers: { "Content-Type": "application/json" } });
    try {
      if (req.method !== "POST") throw new Refused("bad_action", 405);
      // who is calling: the server itself reads the user from the token
      const token = (req.headers.get("Authorization") ?? "").replace(/^Bearer\s+/i, "");
      const { data, error } = await admin.auth.getUser(token);
      if (error || !data?.user) throw new Refused("no_login", 401);
      await rpc("admin_actor", { p_actor: data.user.id });
      const body = await req.json().catch(() => null);
      if (!body) throw new Refused("bad_action");
      return answer(200, { ok: true, ...(await run(data.user.id, body)) });
    } catch (e) {
      if (e instanceof Refused) return answer(e.status, { error: e.code });
      console.error(e);
      return answer(500, { error: "server" });
    }
  };
}

const client = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!, {
  auth: { persistSession: false, autoRefreshToken: false },
});
Deno.serve(createHandler(client));
