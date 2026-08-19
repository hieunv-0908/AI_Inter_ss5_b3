# BÀI 3: Giải pháp Lập trình phòng thủ chống ảo tưởng tham số

## 1. Phân tích các lỗi logic và điểm yếu

### Lỗi 1: NullPointerException
- **Vấn đề**: Phương thức sử dụng các tham số String thô (checkIn, checkOut, roomType) mà không kiểm tra null
- **Hậu quả**: Khi LLM truyền null cho bất kỳ tham số nào, các phương thức như `LocalDate.parse()` hoặc `equalsIgnoreCase()` sẽ ném NullPointerException
- **Nguyên nhân**: Thiếu kiểm tra null trước khi sử dụng tham số

### Lỗi 2: DateTimeParseException
- **Vấn đề**: `LocalDate.parse()` mặc định chấp nhận định dạng ISO-8601 (yyyy-MM-dd), nhưng LLM có thể truyền các định dạng khác như "15-07-2026"
- **Hậu quả**: Parse thất bại gây DateTimeParseException, crash ứng dụng
- **Nguyên nhân**: Không kiểm tra định dạng ngày trước khi parse, không sử dụng DateTimeFormatter cụ thể

### Lỗi 3: Exception làm gián đoạn hội thoại
- **Vấn đề**: Ném `IllegalArgumentException` ở tầng Tool sẽ ngắt kết nối Spring AI Engine
- **Hậu quả**: Ứng dụng sập HTTP 500, AI không thể tiếp tục hội thoại để yêu cầu người dùng sửa tham số
- **Nguyên nhân**: Sử dụng Exception để xử lý lỗi nghiệp vụ thay vì trả về response có cấu trúc

### Lỗi 4: Thiếu encapsulation dữ liệu
- **Vấn đề**: Sử dụng các tham số String thô khiến Spring AI không sinh được JSON Schema chặt chẽ
- **Hậu quả**: LLM dễ dàng truyền dữ liệu không hợp lệ
- **Nguyên nhân**: Không sử dụng DTO/Record để đóng gói tham số đầu vào và đầu ra

## 2. Giải trình giải pháp validate dữ liệu phòng thủ

### Chiến lược phòng thủ đa lớp:

**Lớp 1 - Encapsulation**: 
- Sử dụng `RoomCheckRequest` record để đóng gói tham số đầu vào
- Sử dụng `RoomCheckResponse` record để đóng gói kết quả đầu ra
- Giúp Spring AI sinh JSON Schema chặt chẽ hơn

**Lớp 2 - Null Safety**:
- Kiểm tra null cho tất cả các trường của Request
- Trả về response với `isSuccess = false` thay vì ném Exception

**Lớp 3 - Format Validation**:
- Sử dụng Regex để kiểm tra định dạng ngày trước khi parse
- Chỉ chấp nhận định dạng yyyy-MM-dd (ISO-8601)
- Tránh DateTimeParseException

**Lớp 4 - Business Logic Validation**:
- Kiểm tra ngày nhận phòng phải trước ngày trả phòng
- Kiểm tra roomType không được rỗng
- Tất cả lỗi đều trả về response có cấu trúc với message chi tiết

**Lớp 5 - Graceful Error Handling**:
- Tuyệt đối không ném Exception làm crash ứng dụng
- AI đọc message từ response để tự động yêu cầu người dùng đính chính
- Giữ nguyên kết nối hội thoại

## 3. Mã nguồn Java sau khi refactor

### File: RoomCheckRequest.java
```java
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
```

### File: RoomCheckResponse.java
```java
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
```

### File: BookingService.java
```java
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
```

## 4. Lợi ích của giải pháp

1. **An toàn**: Không còn NullPointerException hay DateTimeParseException crash ứng dụng
2. **Tin cậy**: Luôn trả về response có cấu trúc, AI có thể đọc và phản hồi phù hợp
3. **Duy trì hội thoại**: Không ngắt kết nối Spring AI Engine, AI có thể yêu cầu người dùng sửa tham số
4. **Schema chặt chẽ**: Record giúp Spring AI sinh JSON Schema chính xác hơn
5. **Dễ bảo trì**: Logic validation rõ ràng, dễ mở rộng
6. **User-friendly**: Message lỗi chi tiết giúp người dùng biết cách sửa
