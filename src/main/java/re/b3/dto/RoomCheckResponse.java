package re.b3.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Record đóng gói kết quả đầu ra cho kiểm tra phòng trống
 * Chứa thông tin trạng thái, kết quả, giá và message chi tiết
 */
public record RoomCheckResponse(
        @JsonProperty("isSuccess")
        boolean isSuccess,

        @JsonProperty("isAvailable")
        boolean isAvailable,

        @JsonProperty("pricePerNight")
        long pricePerNight,

        @JsonProperty("message")
        String message
) {
    /**
     * Factory method tạo response lỗi
     */
    public static RoomCheckResponse error(String message) {
        return new RoomCheckResponse(false, false, 0, message);
    }

    /**
     * Factory method tạo response thành công
     */
    public static RoomCheckResponse success(boolean isAvailable, long pricePerNight, String message) {
        return new RoomCheckResponse(true, isAvailable, pricePerNight, message);
    }
}
