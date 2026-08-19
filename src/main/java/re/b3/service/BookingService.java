package re.b3.service;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Service;
import re.b3.dto.RoomCheckRequest;
import re.b3.dto.RoomCheckResponse;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.Map;

/**
 * Service kiểm tra phòng trống với lập trình phòng thủ
 * Không ném Exception, luôn trả về response có cấu trúc
 */
@Service
public class BookingService {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final String DATE_REGEX = "^\\d{4}-\\d{2}-\\d{2}$";

    // Giá phòng theo loại (giả lập database)
    private static final Map<String, Long> ROOM_PRICES = new HashMap<>();

    static {
        ROOM_PRICES.put("Deluxe", 1500000L);
        ROOM_PRICES.put("Standard", 800000L);
        ROOM_PRICES.put("Suite", 2500000L);
    }

    @Tool(description = "Kiểm tra phòng trống khách sạn. " +
            "Yêu cầu: checkIn và checkOut phải theo định dạng yyyy-MM-dd (ví dụ: 2026-07-15). " +
            "Ngày nhận phòng phải trước ngày trả phòng.")
    public RoomCheckResponse getRoomAvailability(RoomCheckRequest request) {
        // 1. Kiểm tra null cho toàn bộ request
        if (request == null) {
            return RoomCheckResponse.error("Dữ liệu đầu vào không được để trống.");
        }

        // 2. Kiểm tra null từng trường
        if (request.checkIn() == null || request.checkIn().isBlank()) {
            return RoomCheckResponse.error("Ngày nhận phòng (checkIn) không được để trống.");
        }

        if (request.checkOut() == null || request.checkOut().isBlank()) {
            return RoomCheckResponse.error("Ngày trả phòng (checkOut) không được để trống.");
        }

        if (request.roomType() == null || request.roomType().isBlank()) {
            return RoomCheckResponse.error("Loại phòng (roomType) không được để trống.");
        }

        // 3. Kiểm tra định dạng ngày bằng Regex trước khi parse
        if (!request.checkIn().matches(DATE_REGEX)) {
            return RoomCheckResponse.error(
                    "Ngày nhận phòng không đúng định dạng. Vui lòng sử dụng định dạng yyyy-MM-dd (ví dụ: 2026-07-15)."
            );
        }

        if (!request.checkOut().matches(DATE_REGEX)) {
            return RoomCheckResponse.error(
                    "Ngày trả phòng không đúng định dạng. Vui lòng sử dụng định dạng yyyy-MM-dd (ví dụ: 2026-07-15)."
            );
        }

        // 4. Parse ngày với try-catch phòng ngừa DateTimeParseException
        LocalDate start;
        LocalDate end;

        try {
            start = LocalDate.parse(request.checkIn(), DATE_FORMATTER);
            end = LocalDate.parse(request.checkOut(), DATE_FORMATTER);
        } catch (DateTimeParseException e) {
            return RoomCheckResponse.error(
                    "Lỗi khi phân tích ngày tháng. Vui lòng kiểm tra lại định dạng yyyy-MM-dd."
            );
        }

        // 5. Kiểm tra logic nghiệp vụ: ngày nhận phải trước ngày trả
        if (start.isAfter(end) || start.isEqual(end)) {
            return RoomCheckResponse.error(
                    "Ngày nhận phòng phải trước ngày trả phòng ít nhất 1 ngày."
            );
        }

        // 6. Logic nghiệp vụ kiểm tra phòng trống (giả lập database)
        String roomType = request.roomType().trim();
        boolean isAvailable = checkAvailabilityInDatabase(roomType, start, end);
        long pricePerNight = ROOM_PRICES.getOrDefault(roomType, 0L);

        String message;
        if (isAvailable) {
            message = String.format(
                    "Còn phòng trống cho loại %s từ %s đến %s. Giá: %,d VNĐ/đêm.",
                    roomType,
                    request.checkIn(),
                    request.checkOut(),
                    pricePerNight
            );
        } else {
            message = String.format(
                    "Hết phòng cho loại %s từ %s đến %s. Vui lòng chọn ngày khác hoặc loại phòng khác.",
                    roomType,
                    request.checkIn(),
                    request.checkOut()
            );
        }

        return RoomCheckResponse.success(isAvailable, pricePerNight, message);
    }

    /**
     * Giả lập logic kiểm tra phòng trống trong database
     */
    private boolean checkAvailabilityInDatabase(String roomType, LocalDate start, LocalDate end) {
        // Logic giả lập: Deluxe luôn có phòng, các loại khác tùy tình trạng
        // Trong thực tế, đây sẽ là query database
        return "Deluxe".equalsIgnoreCase(roomType);
    }
}
