package org.example.util;

/**
 * 性别编码工具：
 * 0-保密/未知，1-男，2-女
 */
public final class GenderUtil {
    public static final int UNKNOWN = 0;
    public static final int MALE = 1;
    public static final int FEMALE = 2;

    private GenderUtil() {
    }

    public static int normalizeGender(Object rawGender, String idCard) {
        Integer fromInput = parseFromInput(rawGender);
        if (fromInput != null) {
            return fromInput;
        }
        Integer fromIdCard = parseFromIdCard(idCard);
        return fromIdCard == null ? UNKNOWN : fromIdCard;
    }

    public static Integer parseFromIdCard(String idCard) {
        if (idCard == null) {
            return null;
        }
        String text = idCard.trim();
        if (text.length() != 18 || !text.substring(0, 17).chars().allMatch(Character::isDigit)) {
            return null;
        }
        char c = text.charAt(16);
        if (!Character.isDigit(c)) {
            return null;
        }
        int n = c - '0';
        return (n % 2 == 0) ? FEMALE : MALE;
    }

    private static Integer parseFromInput(Object raw) {
        if (raw == null) {
            return null;
        }
        if (raw instanceof Number number) {
            int code = number.intValue();
            if (code >= 0 && code <= 2) {
                return code;
            }
            return null;
        }
        String text = String.valueOf(raw).trim();
        if (text.isEmpty()) {
            return null;
        }
        switch (text.toUpperCase()) {
            case "0":
            case "UNKNOWN":
            case "SECRET":
            case "保密":
            case "未知":
                return UNKNOWN;
            case "1":
            case "MALE":
            case "男":
                return MALE;
            case "2":
            case "FEMALE":
            case "女":
                return FEMALE;
            default:
                return null;
        }
    }
}
