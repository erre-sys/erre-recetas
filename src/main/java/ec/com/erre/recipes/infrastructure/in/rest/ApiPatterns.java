package ec.com.erre.recipes.infrastructure.in.rest;

/** Limits from the contract, shared by the request validations. */
final class ApiPatterns {

    /** {@code Size}: default and maximum page size. */
    static final int PAGE_SIZE_DEFAULT = 20;

    static final int PAGE_SIZE_MAX = 100;

    /** Something other than spaces. */
    static final String NOT_BLANK = ".*\\S.*";

    /** An amount of 0 or more, up to 6 decimals, as text: "0.012", "1500". */
    static final String AMOUNT = "\\d{1,13}(\\.\\d{1,6})?";

    /** A percent from 0 to 100, up to 2 decimals: "0", "12.5", "100". */
    static final String PERCENT = "(100(\\.0{1,2})?|\\d{1,2}(\\.\\d{1,2})?)";

    private ApiPatterns() {}
}
