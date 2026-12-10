package app.garage_manager.core.common

/** Creates entity ids (UUID strings in the app). Injected so tests can use predictable ids. */
fun interface IdGenerator {
    fun newId(): String
}

/** Why a typed value was rejected. */
enum class FieldError {
    REQUIRED,
    INVALID_NUMBER,
    INVALID_DECIMAL,
    INVALID_AMOUNT,
    MUST_BE_POSITIVE,
    DATE_IN_FUTURE,

    /** Fuel: neither the price per litre nor the total was given. */
    PRICE_OR_TOTAL_REQUIRED,

    /** Maintenance schedule: neither a time nor a distance interval was given. */
    INTERVAL_REQUIRED,

    /** Maintenance schedule: the vehicle already has a schedule for this category. */
    ALREADY_SCHEDULED,

    /** An end or expiry date before the start or issue date. */
    END_BEFORE_START,

    /** Reminder: neither a date nor a mileage was given. */
    DUE_REQUIRED,

    /** Document: no file was chosen. */
    FILE_REQUIRED,

    /** A mileage above Numbers.MAX_KM: a typing mistake. */
    KM_TOO_LARGE,

    /** Service: the next due date or mileage is not after the service itself. */
    NEXT_DUE_BEFORE_SERVICE,

    /** A valid number outside the allowed range (the field's hint gives the range). */
    OUT_OF_RANGE,
}
