# מודל מחלקות: פרה

תרשים מחלקות של הפרה, עיצוב מחדש (לא נגזר מהקוד הקיים). שמות המחלקות והשדות באנגלית.
מקורות: סיכום השיחה עם עופר, "רשימת שדות לפגישה עם בנימין", והשדות הטהורים של `CowDetails` הקיימת.

לעריכה: ערוך את הקוד שבבלוק למטה. התצוגה ב-GitHub וב-Android Studio (תוסף Mermaid) מתעדכנת לבד.

```mermaid
classDiagram
    %% Cow domain model, version 1. Class and field names are in English; edit freely.

    class Cow {
        <<abstract>>
        +UUID id
        +int tagNumber
        +String electronicTag
        +Sex sex
        +Date birthDate
        +boolean birthDateEstimated
        +Origin origin
        +CowStatus status
        +Date statusChangedAt
        +DateTime lastSeenAt
        +GeoPoint location
        +String photoUrl
        +String notes
        +ageInMonths() int
        +mother() Mother
        +father() Bull
        +isPurchased() boolean
        +hasOpenEvent() boolean
    }
    class Mother {
        +int calvingsBeforeArrival
        +List~Calf~ calves
        +totalCalvings() int
        +lastCalving() Calving
        +hardCalvingsCount() int
        +isPregnant() boolean
        +expectedCalvingDate() Date
        +needsCalvingAlert() boolean
    }
    class FirstCalver {
        +int ageAtFirstMatingMonths
        +boolean closeWatch
    }
    class Calf {
        +double birthWeightKg
        +DateTime lastSeenWithMotherAt
        +boolean earTagApplied
    }
    class Bull {
        +offspring() List~Calf~
    }

    class PurchaseInfo {
        +String seller
        +Date purchaseDate
        +decimal price
    }
    class Group {
        +String name
        +String color
    }
    class GeoPoint {
        +double latitude
        +double longitude
        +DateTime updatedAt
    }

    class Calving {
        +UUID id
        +DateTime calvedAt
        +CalvingDifficulty difficulty
        +int stillbornCount
        +boolean aborted
        +GeoPoint location
        +String notes
        +String recordedBy
        +DateTime recordedAt
        +litterSize() int
        +isHard() boolean
    }

    class Event {
        <<abstract>>
        +UUID id
        +EventStatus status
        +DateTime openedAt
        +DateTime closedAt
        +String description
        +String recordedBy
        +close(date) void
    }
    class MedicalProblem {
        +String healthIssueCode
        +String diagnosis
    }
    class Pregnancy {
        +Date matingDate
        +Date expectedCalvingDate
    }
    class Injury {
        +String bodyPart
        +String cause
    }
    class Treatment {
        +DateTime treatedAt
        +String description
        +String medication
        +String dose
        +String administeredBy
        +Date nextDoseDate
        +Date withdrawalUntil
    }
    class Vaccination {
        +UUID id
        +Date date
        +String vaccineName
        +String dose
        +String batchNumber
        +Date nextDueDate
        +Date withdrawalUntil
        +String administeredBy
        +decimal cost
        +String notes
    }

    class Sex {
        <<enumeration>>
        MALE
        FEMALE
    }
    class Origin {
        <<enumeration>>
        BORN_IN_HERD
        PURCHASED
    }
    class CowStatus {
        <<enumeration>>
        ACTIVE
        SOLD
        DEAD
    }
    class EventStatus {
        <<enumeration>>
        OPEN
        CLOSED
    }
    class CalvingDifficulty {
        <<enumeration>>
        NONE
        EASY_PULL
        HARD_PULL
        CAESAREAN
        WRONG_POSITION
    }

    Cow <|-- Mother
    Mother <|-- FirstCalver
    Cow <|-- Calf
    Cow <|-- Bull

    Cow "1" *-- "0..1" PurchaseInfo : purchase
    Cow "0..*" --> "0..1" Group : group
    Cow "1" *-- "0..*" Event : events
    Cow "1" *-- "0..*" Vaccination : vaccinations
    Mother "1" *-- "0..*" Calving : calvings
    Calving "0..1" --> "0..*" Calf : calves
    Calving "0..*" --> "0..1" Bull : sire

    Event <|-- MedicalProblem
    Event <|-- Pregnancy
    Event <|-- Injury
    Event "1" *-- "0..*" Treatment : treatments
    Pregnancy "0..1" --> "0..1" Calving : endedBy

    note for Cow "PURCHASED: purchase is set. BORN_IN_HERD: mother and father come from the Calving that lists this cow in calves"
    note for Mother "calvingsBeforeArrival counts calvings before purchase (no history). The alert is: calving expected soon and a hard calving in the past"
    note for FirstCalver "Becomes a Mother after the first calving, so the object has to be converted (same id)"
```
