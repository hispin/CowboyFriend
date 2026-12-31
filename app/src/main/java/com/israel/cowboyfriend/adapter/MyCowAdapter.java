package com.israel.cowboyfriend.adapter;

import static com.israel.cowboyfriend.global.ConstsKt.ACTION_ADD_EVENT_TYPE;
import static com.israel.cowboyfriend.global.ConstsKt.ACTION_EDIT_COW_TYPE;
import static com.israel.cowboyfriend.global.ConstsKt.ACTION_SHOW_HISTORY_TYPE;
import static com.israel.cowboyfriend.global.ConstsKt.ACTION_SHOW_CALF_TYPE;
import static com.israel.cowboyfriend.global.ConstsKt.ACTION_SHOW_CALVINGS_TYPE;
import static com.israel.cowboyfriend.global.ConstsKt.ACTION_SHOW_MOM_TYPE;
import static com.israel.cowboyfriend.global.ConstsKt.ACTION_OPEN_CALF_TYPE;
import static com.israel.cowboyfriend.global.ConstsKt.ACTION_OPEN_CARD_TYPE;
import static com.israel.cowboyfriend.global.ConstsKt.ACTION_SHOW_COMMENT_TYPE;
import static com.israel.cowboyfriend.global.ConstsKt.ACTION_SHOW_HEALTH_TYPE;
import static com.israel.cowboyfriend.global.ConstsKt.ACTION_SHOW_LARGE_TYPE;
import static com.israel.cowboyfriend.global.ConstsKt.ACTION_TAKE_PHOTO_TYPE;
import static com.israel.cowboyfriend.global.ConstsKt.NONE_TYPE;
import static com.israel.cowboyfriend.global.SysMethodDateKt.getStringFromCalendar;

import android.content.Context;
import android.content.res.ColorStateList;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.widget.TextViewCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.israel.cowboyfriend.R;
import com.israel.cowboyfriend.UI.helper.CowCardEvents;
import com.israel.cowboyfriend.UI.groups.GroupLine;
import com.israel.cowboyfriend.classes.Calf;
import com.israel.cowboyfriend.classes.Cow;
import com.israel.cowboyfriend.classes.HealthIssues;
import com.israel.cowboyfriend.classes.Mom;
import com.israel.cowboyfriend.UI.Unmarked;
import com.israel.cowboyfriend.global.CowIssues;
import com.israel.cowboyfriend.global.CowLabels;
import com.israel.cowboyfriend.interfaces.InterOnItemClickListener;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Objects;


/**
 * The list of cow cards. A card only SHOWS the data (colored chips and icons); everything is edited in the edit
 * window that the fragment opens when the card, or its pencil badge, is tapped.
 */
public class MyCowAdapter extends RecyclerView.Adapter<MyCowAdapter.MyViewHolder> {


    private ArrayList<Cow> cows;
    private final InterOnItemClickListener listener;


    /**
     * Initialize the dataset of the Adapter.
     *
     * @param cows String[] containing the data to populate views to be used
     * by RecyclerView.
     */

    public MyCowAdapter(ArrayList<Cow> cows, Context context, InterOnItemClickListener listener) {
        this.cows = cows;
        this.listener = listener;
    }


    public void setCows(ArrayList<Cow> cows) {
        this.cows = cows;
    }

    // Create new views (invoked by the layout manager)
    @NonNull
    @Override
    public MyViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_cow, parent, false);

        return new MyViewHolder(view,parent.getContext());
    }

    // Replace the contents of a view (invoked by the layout manager)
    @Override
    public void onBindViewHolder(@NonNull MyViewHolder holder, int position) {
        holder.bind(cows.get(position), listener,position);
    }

    // Return the size of your dataset (invoked by the layout manager)
    @Override
    public int getItemCount() {
        return cows.size();
    }

    /**
     * Provide a reference to the type of views that you are using
     * (custom ViewHolder).
     */
    public static class MyViewHolder extends RecyclerView.ViewHolder{

        final Context context;
        final ImageView ivCowImg;
        final ImageView ivEditCow;
        //small camera: take a new picture of the cow
        final ImageView ivCowCamera;
        final TextView tvCowNum;
        //the last two digits of the birth year, next to the number
        final TextView tvCowYear;
        final TextView tvCowType;
        //the group and the grazing area of the animal
        final TextView tvPasture;
        final TextView tvMonNum;
        //number of calvings (first-cow and cow only)
        final TextView tvCalvings;
        //a hard calving in the last days (rust chip)
        final TextView tvHardCalving;
        final TextView tvNursing;
        //amber chips: "mom seen, calf not" (on the calf) and "calf not seen" (on its mother)
        final TextView tvMomSeenCalfNot;
        final TextView tvCalfNotSeen;
        //rust chips: "calf seen, mom not" (on the calf, and on its mother)
        final TextView tvCalfSeenMomNot;
        final TextView tvMomNotSeen;
        //the calves a mother raises now: one chip each ("calf 90 ’26"), up to three
        final TextView[] tvCalfLinks;
        //offline: a change of the cow waits to be sent
        final TextView tvPending;
        final TextView tvLastSeen;
        final TextView tvWithMomStatus;
        final TextView tvEarTagStatus;
        final TextView tvCorpseStamp;
        final TextView tvLastDateLocation;
        final TextView tvComment;
        //health problems of the cow (rust chip, hidden when there is none)
        final TextView tvHealth;
        //the events and the last treatment of the cow, and the "+ event" button (filled by CowCardEvents)
        final CowCardEvents.Chips eventChips;
        //colored top band of the card (turquoise = seen today, brass = not seen today, iron = corpse)
        final View vSeenStrip;

        public MyViewHolder(@NonNull View itemView, Context context) {
            super(itemView);
            this.context = context;
            ivCowImg = itemView.findViewById(R.id.ivCowImg);
            ivEditCow = itemView.findViewById(R.id.ivEditCow);
            ivCowCamera = itemView.findViewById(R.id.ivCowCamera);
            tvCowNum = itemView.findViewById(R.id.tvCowNum);
            tvCowYear = itemView.findViewById(R.id.tvCowYear);
            tvCowType = itemView.findViewById(R.id.tvCowType);
            tvPasture = itemView.findViewById(R.id.tvPasture);
            tvMonNum = itemView.findViewById(R.id.tvMonNum);
            tvCalvings = itemView.findViewById(R.id.tvCalvings);
            tvHardCalving = itemView.findViewById(R.id.tvHardCalving);
            tvNursing = itemView.findViewById(R.id.tvNursing);
            tvMomSeenCalfNot = itemView.findViewById(R.id.tvMomSeenCalfNot);
            tvCalfNotSeen = itemView.findViewById(R.id.tvCalfNotSeen);
            tvCalfSeenMomNot = itemView.findViewById(R.id.tvCalfSeenMomNot);
            tvMomNotSeen = itemView.findViewById(R.id.tvMomNotSeen);
            tvCalfLinks = new TextView[]{
                    itemView.findViewById(R.id.tvCalfLink1), itemView.findViewById(R.id.tvCalfLink2), itemView.findViewById(R.id.tvCalfLink3)};
            tvPending = itemView.findViewById(R.id.tvPending);
            tvLastSeen = itemView.findViewById(R.id.tvLastSeen);
            tvWithMomStatus = itemView.findViewById(R.id.tvWithMomStatus);
            tvEarTagStatus = itemView.findViewById(R.id.tvEarTagStatus);
            tvCorpseStamp = itemView.findViewById(R.id.tvCorpseStamp);
            tvLastDateLocation = itemView.findViewById(R.id.tvLastDateLocation);
            tvComment = itemView.findViewById(R.id.tvComment);
            tvHealth = itemView.findViewById(R.id.tvHealth);
            eventChips = new CowCardEvents.Chips(
                    itemView.findViewById(R.id.tvEvent1), itemView.findViewById(R.id.tvEvent2), itemView.findViewById(R.id.tvEventMore),
                    itemView.findViewById(R.id.tvLastTreatment), itemView.findViewById(R.id.tvAddEvent), itemView.findViewById(R.id.tvWeight));
            vSeenStrip = itemView.findViewById(R.id.vSeenStrip);
            //the card is kept as a ready picture, so a scroll only moves it and does not draw its corners, frames and letters again
            itemView.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        }

        public void bind(final Cow item, final InterOnItemClickListener listener, int position) {
            //the card number: only the value, the "№" sign replaces the long label (an animal without a number: see Unmarked)
            tvCowNum.setText(Unmarked.numberWithSign(context, item));

            //the birth year (from created_at) as two digits next to the number: 2025 -> 25
            if(item.getCreated_at()!=null){
                Calendar birth = Calendar.getInstance();
                birth.setTimeInMillis(item.getCreated_at());
                int year = birth.get(Calendar.YEAR);
                tvCowYear.setText(String.format(java.util.Locale.US, "%02d", year % 100));
                tvCowYear.setContentDescription(String.format(context.getString(R.string.birth_year_description), year));
                tvCowYear.setVisibility(View.VISIBLE);
            }else{
                tvCowYear.setVisibility(View.GONE);
            }

            //the cow type and the gender are saved in Hebrew: they are shown in the language of the app, as one plain line under the number
            //("cow · female"; each part only when it is known)
            String cowType = item.getCowType();
            String typeLine = CowLabels.INSTANCE.typeAndGender(context, cowType, item.getGender());
            if(!typeLine.isEmpty()){
                tvCowType.setText(typeLine);
                tvCowType.setVisibility(View.VISIBLE);
            }else{
                tvCowType.setVisibility(View.GONE);
            }

            GroupLine.showOnCard(context, tvPasture, item);

            //the mom chip is shown only when the cow has a mom number
            if(item.getNumber_mom()!=null){
                //the mother is named like in the mother list of the new cow screen: her number and, after an apostrophe, the last
                //two digits of her birth year ("12 ’24"), the year smaller and brown like the year in the head of the card
                String momName = item.getMomLabel() != null ? item.getMomLabel() : String.valueOf(item.getNumber_mom());
                String momText = String.format(context.getString(R.string.card_mom), CowLabels.INSTANCE.momLabelForScreen(momName));
                tvMonNum.setText(CowLabels.INSTANCE.styleMomYear(momText, ContextCompat.getColor(context, R.color.ww_saddle)));
                tvMonNum.setVisibility(View.VISIBLE);
            }else if(item.getMomId() != null && Unmarked.isOn(context)){
                //the mother is known and she has no number
                tvMonNum.setText(String.format(context.getString(R.string.card_mom), context.getString(R.string.unmarked_female)));
                tvMonNum.setVisibility(View.VISIBLE);
            }else if(CowLabels.INSTANCE.typeIndex(cowType) == CowLabels.TYPE_CALF){
                //a calf whose mother nobody saw is recorded with an unknown mother: the card says so
                tvMonNum.setText(R.string.card_mom_unknown);
                tvMonNum.setVisibility(View.VISIBLE);
            }else{
                tvMonNum.setVisibility(View.GONE);
            }

            //the number of calvings exists only for a first-cow and a cow (an unknown number counts as 0)
            int typeIndex = CowLabels.INSTANCE.typeIndex(cowType);
            if((typeIndex == CowLabels.TYPE_FIRST_COW || typeIndex == CowLabels.TYPE_COW) && !item.isCorpse()){
                //the number of calvings is a field of a mother
                Integer calvings = item instanceof Mom ? ((Mom) item).getNum_of_calvings() : null;
                String calvingsText = context.getString(R.string.card_calvings, calvings != null ? calvings : 0);
                //abortions are in the list of the calvings but they are not calvings: their number is shown next to the number of calvings, only when there is one
                int abortions = item instanceof Mom ? ((Mom) item).abortionsCount() : 0;
                if(abortions > 0) calvingsText += context.getString(R.string.card_abortions_suffix, abortions);
                tvCalvings.setText(calvingsText);
                tvCalvings.setVisibility(View.VISIBLE);
            }else{
                tvCalvings.setVisibility(View.GONE);
            }

            //offline: a small faded chip while a change of the cow waits to be sent
            tvPending.setVisibility(item.getPendingSync() ? View.VISIBLE : View.GONE);

            //a mother that calved and whose calf is not weaned yet: a green "calving mother" chip (the mark is worked out when the list is loaded)
            tvNursing.setVisibility(!item.isCorpse() && item.isNursing() ? View.VISIBLE : View.GONE);

            //the chips that lead to another animal: the calvings of a mother (the list of them), her calf (when she raises one), and the mother of a calf
            tvCalvings.setOnClickListener(view -> listener.onItemClick(item, NONE_TYPE, position, ACTION_SHOW_CALVINGS_TYPE));
            tvNursing.setOnClickListener(view -> listener.onItemClick(item, NONE_TYPE, position, ACTION_SHOW_CALF_TYPE));
            tvMonNum.setOnClickListener(view -> listener.onItemClick(item, NONE_TYPE, position, ACTION_SHOW_MOM_TYPE));

            //a hard calving in the last days: a rust chip (a dead cow shows nothing)
            tvHardCalving.setVisibility(!item.isCorpse() && CowIssues.INSTANCE.isInHardCalvingPeriod(item, System.currentTimeMillis())
                    ? View.VISIBLE : View.GONE);

            //the with mom and ear tag chips exist only for calves
            boolean isCalf = CowLabels.INSTANCE.typeIndex(cowType) == CowLabels.TYPE_CALF;
            boolean isCorpse = item.isCorpse();

            showSeenAndStrip(item, isCorpse);

            //corpse: a dark stamp with a skull; the seen / with mom / ear tag chips are not relevant for a dead cow
            tvCorpseStamp.setVisibility(isCorpse ? View.VISIBLE : View.GONE);

            if(isCalf && !isCorpse){
                //with mom: green when the cow was seen with its mother at the last visit, red when not
                //with mom is a field of a calf
                Long withMomAt = item instanceof Calf ? ((Calf) item).getWith_mom() : null;
                boolean withMom = withMomAt!=null
                        && Objects.equals(item.getLast_seen_at(), withMomAt);
                setChip(tvWithMomStatus,
                        withMom ? R.drawable.shape_ww_chip_ok_bg : R.drawable.shape_ww_chip_bad_bg,
                        R.drawable.ic_chip_cow,
                        withMom ? R.color.ww_turquoise_dark : R.color.ww_rust_dark,
                        withMom ? R.string.status_with_mom : R.string.status_no_mom);
                tvWithMomStatus.setVisibility(View.VISIBLE);

                //ear tag: green tag when the calf is marked, red when not
                boolean marked = Boolean.TRUE.equals(item.isMarkedTag());
                setChip(tvEarTagStatus,
                        marked ? R.drawable.shape_ww_chip_ok_bg : R.drawable.shape_ww_chip_bad_bg,
                        R.drawable.ic_chip_tag,
                        marked ? R.color.ww_turquoise_dark : R.color.ww_rust_dark,
                        marked ? R.string.status_tag_yes : R.string.status_tag_no);
                //an app that does not use the ear tag does not show it
                tvEarTagStatus.setVisibility(context.getResources().getBoolean(R.bool.has_ear_tag) ? View.VISIBLE : View.GONE);
            }else{
                tvWithMomStatus.setVisibility(View.GONE);
                tvEarTagStatus.setVisibility(View.GONE);
            }

            //the location chip (the date of the last location) is not shown on the card any more, to leave room for the more important chips (the
            //location itself is still saved and shown on the map); the view stays in the layout and can be shown again here
            tvLastDateLocation.setVisibility(View.GONE);


            //the calves that a mother is raising now: a chip for each, "calf 90 ’26" (a tap opens the calf); nothing for a dead animal or one that raises none
            java.util.List<kotlin.Pair<Integer, String>> calves = item.isCorpse() ? java.util.Collections.emptyList() : item.getNursingCalves();
            for(int i = 0; i < tvCalfLinks.length; i++){
                final TextView chip = tvCalfLinks[i];
                if(i < calves.size()){
                    final int calfId = calves.get(i).getFirst();
                    String calfText = String.format(context.getString(R.string.card_calf_chip), CowLabels.INSTANCE.momLabelForScreen(calves.get(i).getSecond()));
                    chip.setText(CowLabels.INSTANCE.styleMomYear(calfText, ContextCompat.getColor(context, R.color.ww_saddle)));
                    chip.setVisibility(View.VISIBLE);
                    chip.setOnClickListener(view -> listener.onItemClick(item, calfId, position, ACTION_OPEN_CALF_TYPE));
                }else{
                    chip.setVisibility(View.GONE);
                    chip.setOnClickListener(null);
                }
            }
            //the mother of this calf was seen today and the calf was not (an amber chip), and the mother of such a calf: "calf not seen" (tap = the calf)
            boolean showMomSeen = !item.isCorpse() && item.getMomSeenCalfNot();
            tvMomSeenCalfNot.setVisibility(showMomSeen ? View.VISIBLE : View.GONE);
            tvMomSeenCalfNot.setOnClickListener(view -> listener.onItemClick(item, NONE_TYPE, position, ACTION_SHOW_MOM_TYPE));
            boolean showCalfNotSeen = !item.isCorpse() && item.getCalfNotSeen();
            tvCalfNotSeen.setVisibility(showCalfNotSeen ? View.VISIBLE : View.GONE);
            tvCalfNotSeen.setOnClickListener(view -> listener.onItemClick(item, NONE_TYPE, position, ACTION_SHOW_CALF_TYPE));
            //the opposite: the calf was seen and its mother was not (on the calf: a tap opens the mother), and on the mother: her calf was seen and she was not
            boolean showCalfSeen = !item.isCorpse() && item.getCalfSeenMomNot();
            tvCalfSeenMomNot.setVisibility(showCalfSeen ? View.VISIBLE : View.GONE);
            tvCalfSeenMomNot.setOnClickListener(view -> listener.onItemClick(item, NONE_TYPE, position, ACTION_SHOW_MOM_TYPE));
            boolean showMomNotSeen = !item.isCorpse() && item.getMomNotSeen();
            tvMomNotSeen.setVisibility(showMomNotSeen ? View.VISIBLE : View.GONE);
            tvMomNotSeen.setOnClickListener(view -> listener.onItemClick(item, NONE_TYPE, position, ACTION_SHOW_CALF_TYPE));

            //comment: "has a comment" with a speaker (tap = the comment window, read aloud) or a faded "no comment"
            boolean hasComment = item.getComment()!=null && !item.getComment().trim().isEmpty();
            tvComment.setText(hasComment ? R.string.has_comment : R.string.status_no_comment);
            tvComment.setCompoundDrawablesRelativeWithIntrinsicBounds(
                    hasComment ? R.drawable.ic_chip_speaker : R.drawable.ic_chip_note, 0, 0, 0);
            tvComment.setAlpha(hasComment ? 1f : 0.55f);
            tvComment.setClickable(hasComment);
            tvComment.setOnClickListener(hasComment
                    ? view -> listener.onItemClick(item,NONE_TYPE,position,ACTION_SHOW_COMMENT_TYPE) : null);

            //health problems: one rust chip - the name of the problem when there is one, or the number of problems; tap = the
            //list of them. a corpse shows no health problems
            //the events and the treatments are chips of their own (CowCardEvents); the old chip of the problems is only for an animal that has
            //no events yet (a row that only has the column health_issues), so a problem is not shown twice
            final java.util.List<String> health = item.getHealthIssues();
            if(!isCorpse && !health.isEmpty() && item.getEvents().isEmpty()){
                //only a state of the cow (pregnant) is not a problem: the chip is the quiet sand one, not the rust one
                boolean isProblem = item.hasHealthProblem();
                setChip(tvHealth, isProblem ? R.drawable.shape_ww_chip_bad_bg : R.drawable.shape_ww_chip_info_bg,
                        isProblem ? R.drawable.ic_chip_health : R.drawable.ic_chip_cow,
                        isProblem ? R.color.ww_rust_dark : R.color.ww_ink, 0);
                tvHealth.setText(health.size() == 1
                        ? HealthIssues.INSTANCE.labels(context, health).get(0)
                        : context.getString(R.string.health_chip_count, health.size()));
                tvHealth.setVisibility(View.VISIBLE);
                tvHealth.setOnClickListener(view -> listener.onItemClick(item,NONE_TYPE,position,ACTION_SHOW_HEALTH_TYPE));
            }else{
                tvHealth.setVisibility(View.GONE);
                tvHealth.setOnClickListener(null);
            }

            //the events (open and closed lately), the last treatment and the "+ event" button: a tap on a chip opens the history, a tap on
            //the button opens the menu (an event, a treatment, the history)
            CowCardEvents.bind(context, item, eventChips, System.currentTimeMillis(),
                    () -> listener.onItemClick(item, NONE_TYPE, position, ACTION_SHOW_HISTORY_TYPE),
                    () -> listener.onItemClick(item, NONE_TYPE, position, ACTION_ADD_EVENT_TYPE));

            //the photo opens the large picture (an animal without one: the window that takes a picture), the pencil badge and the rest of the card
            //open the edit window (the rest of the card: the card screen, in an app that has one)
            ivCowImg.setOnClickListener(view -> listener.onItemClick(item,NONE_TYPE,position,
                    item.getImage_url() == null ? ACTION_TAKE_PHOTO_TYPE : ACTION_SHOW_LARGE_TYPE));
            showImage(item, ivCowImg);

            ivEditCow.setOnClickListener(view -> listener.onItemClick(item,NONE_TYPE,position,ACTION_EDIT_COW_TYPE));
            itemView.setOnClickListener(view -> listener.onItemClick(item,NONE_TYPE,position,ACTION_OPEN_CARD_TYPE));

            //the small camera opens the window that takes a new picture of the cow
            ivCowCamera.setOnClickListener(view -> listener.onItemClick(item,NONE_TYPE,position,ACTION_TAKE_PHOTO_TYPE));

            //the own look of the card, in an app that has one
            CowCardLook.applyTo(itemView, item);
        }

        /**
         * the seen chip and the color of the top band: corpse = no chip and an iron band, seen today = green chip
         * with a check and a turquoise band, otherwise an amber warning chip with the date of the last visit
         */
        private void showSeenAndStrip(Cow item, boolean isCorpse){
            if(isCorpse){
                colorStrip(R.color.ww_iron);
                tvLastSeen.setVisibility(View.GONE);
                return;
            }
            tvLastSeen.setVisibility(View.VISIBLE);
            boolean seenToday = false;
            String dateString = null;
            if(item.getLast_seen_at()!=null){
                Calendar date = Calendar.getInstance();
                date.setTimeInMillis(item.getLast_seen_at());
                dateString = getStringFromCalendar(date, "dd/MM/yy", context);
                Calendar cal = Calendar.getInstance();
                seenToday = date.get(Calendar.DAY_OF_MONTH)==cal.get(Calendar.DAY_OF_MONTH)
                        && date.get(Calendar.MONTH)==cal.get(Calendar.MONTH)
                        && date.get(Calendar.YEAR)==cal.get(Calendar.YEAR);
            }
            colorStrip(seenToday ? R.color.ww_turquoise : R.color.ww_brass);
            if(seenToday){
                setChip(tvLastSeen, R.drawable.shape_ww_chip_ok_bg, R.drawable.ic_chip_check,
                        R.color.ww_turquoise_dark, R.string.status_seen_today);
            }else{
                setChip(tvLastSeen, R.drawable.shape_ww_chip_warn_bg, R.drawable.ic_chip_warning,
                        R.color.ww_saddle_dark, 0);
                tvLastSeen.setText(dateString != null
                        ? String.format(context.getString(R.string.status_not_seen_since), dateString)
                        : context.getString(R.string.last_not_seen));
            }
        }

        //the band keeps its shape (the top corners of the card), only its color changes
        private void colorStrip(int colorRes){
            vSeenStrip.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(context, colorRes)));
        }

        /**
         * one status chip: background (green / amber / red / neutral), the icon in front and the text color;
         * the icon takes the color of the text. textRes 0 = the caller sets the text
         */
        private void setChip(TextView chip, int backgroundRes, int iconRes, int colorRes, int textRes){
            int color = ContextCompat.getColor(context, colorRes);
            chip.setBackgroundResource(backgroundRes);
            chip.setCompoundDrawablesRelativeWithIntrinsicBounds(iconRes, 0, 0, 0);
            TextViewCompat.setCompoundDrawableTintList(chip, ColorStateList.valueOf(color));
            chip.setTextColor(color);
            if(textRes != 0){
                chip.setText(textRes);
            }
        }

        /**
         * show the picture of the cow in the round image of its card
         * @param item the cow whose picture is shown
         * @param ivCowImg the round image of the card
         */
        public void showImage(Cow item, ImageView ivCowImg){
            try {
                Glide.with(context)
                        .load(item.getImage_url())
                        //.placeholder(R.drawable.logo_unit_image_placeholder)
                        //.error(R.drawable.logo_unit_image_placeholder)
                        //the picture is decoded at the size of the round photo and not drawn with a fade-in, so it appears at once while scrolling
                        .override(240, 240)
                        .dontAnimate()
                        .circleCrop()
                        //an animal that was saved without a picture
                        .fallback(R.drawable.ic_no_photo)
                        .into(ivCowImg);
            } catch(Exception e1) {
                Log.e("MyCowAdapter", "the picture of the cow was not shown", e1);
            }
        }

    }


}
