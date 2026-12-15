package com.sivi.wallet.exception;

import lombok.Getter;

@Getter
public enum ErrorCode {
    SUCCESS("2000", "Thao tác thành công"),
    USER_ALREADY_EXISTS("4001", "Tên đăng nhập hoặc email đã tồn tại trong hệ thống"),
    INVALID_CREDENTIALS("4002", "Tên đăng nhập hoặc mật khẩu không chính xác"),
    WALLET_NOT_FOUND("4003", "Không tìm thấy ví tiền yêu cầu"),
    INSUFFICIENT_BALANCE("4004", "Số dư trong ví không đủ để thực hiện giao dịch"),
    UNAUTHORIZED("4005", "Bạn không có quyền thực hiện thao tác này hoặc phiên đăng nhập đã hết hạn"),
    BAD_REQUEST("4006", "Yêu cầu không hợp lệ"),
    CATEGORY_NOT_FOUND("4007", "Không tìm thấy danh mục yêu cầu" ),
    ALREADY_JOINED("4008", "Đã tham gia nhóm trước đó"),
    USER_NOT_FOUND("4009", "Không tìm thấy người dùng yêu cầu"),
    GROUP_NOT_FOUND("4010", "Không tìm thấy nhóm yêu cầu"),
    MEMBER_NOT_IN_GROUP("4011", "Một hoặc nhiều thành viên không thuộc nhóm này"),
    BILL_NOT_FOUND("4012", "Không tìm thấy hóa đơn yêu cầu"),
    BILL_ALREADY_HAS_PAYMENTS("4013", "Hóa đơn đã có người thanh toán nợ, không thể hủy hoặc xóa"),
    INTERNAL_SERVER_ERROR("5000", "Lỗi hệ thống nội bộ, vui lòng thử lại sau"),
    INVALID_REFRESH_TOKEN("4010", "Phiên làm việc không hợp lệ hoặc đã bị thu hồi"),
    REFRESH_TOKEN_EXPIRED("4011", "Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại"),;


    private final String code;
    private final String message;

    ErrorCode(String code, String message) {
        this.code = code;
        this.message = message;
    }
}