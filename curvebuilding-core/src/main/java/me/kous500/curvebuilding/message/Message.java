package me.kous500.curvebuilding.message;

/**
 * The messages in the message files ({@code messages/<language>.yml}). {@code {0}}, {@code {1}}, ... in a message are
 * replaced with the arguments given with it, in that order.
 */
public enum Message {
    NON_PLAYER_EXECUTION("non-player-execution"),
    INCORRECT_ARGUMENT("incorrect-argument"),
    RELOADED("reloaded"),
    POS_NOT_EXIST("pos-not-exist"),
    POS_N("pos-N"),
    POS_NF("pos-Nf"),
    POS_NB("pos-Nb"),
    POS_SET("pos-set"),
    POS_CLEAR("pos-clear"),
    POS_CLEAR_ALL("pos-clear-all"),
    POS_REMOVE("pos-remove"),
    POS_SHIFT("pos-shift"),
    BC_CHANGED("bc-changed"),
    BC_LENGTH("bc-length"),
    INCOMPLETE_REGION("incomplete-region"),
    INCOMPLETE_POS("incomplete-pos"),
    MAX_CHANGED_BLOCKS("max-changed-blocks"),
    MAX_SET_LENGTH("max-set-length"),
    MAX_POS_VALUE("max-pos-value"),
    CONFIG_VALUE("config-value"),
    CONFIG_SET("config-set"),
    CONFIG_UNKNOWN_KEY("config-unknown-key"),
    CONFIG_INVALID_VALUE("config-invalid-value"),
    CONFIG_NOT_SAVED("config-not-saved"),
    POS_NO_CURVE("pos-no-curve"),
    POS_NAME_EMPTY("pos-name-empty"),
    POS_NAME_TOO_LONG("pos-name-too-long"),
    POS_NAME_INVALID("pos-name-invalid"),
    POS_SAVED("pos-saved"),
    POS_SAVE_EXISTS("pos-save-exists"),
    POS_SAVE_LIMIT("pos-save-limit"),
    POS_SAVE_UNAVAILABLE("pos-save-unavailable"),
    POS_SAVED_NOT_FOUND("pos-saved-not-found"),
    POS_LOADED("pos-loaded"),
    POS_LOAD_UNKNOWN_TYPE("pos-load-unknown-type"),
    POS_DELETED("pos-deleted"),
    POS_LIST_EMPTY("pos-list-empty"),
    POS_LIST_TITLE("pos-list-title"),
    POS_LIST_LOAD("pos-list-load"),
    POS_LIST_INFO("pos-list-info"),
    POS_INFO_CURRENT("pos-info-current"),
    POS_INFO_TYPE("pos-info-type"),
    POS_INFO_WORLD("pos-info-world"),
    POS_INFO_ORIGIN("pos-info-origin"),
    POS_INFO_LENGTH("pos-info-length"),
    POS_INFO_POINTS("pos-info-points"),
    POS_INFO_LOAD_HERE("pos-info-load-here"),
    POS_INFO_LOAD_ORIGINAL("pos-info-load-original"),
    POS_LIST_LENGTH("pos-list-length"),
    POS_LENGTH_UNKNOWN("pos-length-unknown"),
    POS_DELETE_BUTTON("pos-delete-button"),
    POS_DELETE_CONFIRM("pos-delete-confirm"),
    POS_DELETE_CONFIRM_BUTTON("pos-delete-confirm-button"),
    POS_LINK_HOVER("pos-link-hover"),
    POS_INFO_POINTS_TITLE("pos-info-points-title"),
    POS_INFO_NO_POSITION("pos-info-no-position");

    /** The path of the message in the message files. */
    public final String path;

    Message(String key) {
        this.path = "messages." + key;
    }
}
