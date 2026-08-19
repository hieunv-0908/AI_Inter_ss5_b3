package re.b3.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Record đóng gói tham số đầu vào cho kiểm tra phòng trống
 * Giúp Spring AI sinh JSON Schema chặt chẽ hơn
 */
public record RoomCheckRequest(
        @JsonProperty("checkIn")
        @JsonFormat(pattern = "yyyy-MM-dd")
        String checkIn,

        @JsonProperty("checkOut")
        @JsonFormat(pattern = "yyyy-MM-dd")
        String checkOut,

        @JsonProperty("roomType")
        String roomType
) {
    private static final String DATE_REGEX = "^\\d{4}-\\d{2}-\\d{2}$";
    private static final String DATE_FORMAT = "yyyy-MM-dd";

    /**
     * Kiểm tra định dạng ngày tháng bằng Regex
     */
    public boolean isValidDateFormat(String dateStr) {
        if (dateStr == null) return false;
        return dateStr.matches(DATE_REGEX);
    }
}
