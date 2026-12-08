package com.englishplatform.identity.internal.web;

/**
 * Định dạng số điện thoại Việt Nam dùng chung cho các request DTO của identity (BUG-ADM-002): 10
 * chữ số bắt đầu bằng 0, hoặc +84 kèm 9 chữ số. Chuỗi rỗng được chấp nhận vì trường này tùy chọn.
 * Chỉ kiểm khi ghi; dữ liệu cũ sai định dạng vẫn đọc được bình thường.
 */
final class PhoneFormat {

  static final String REGEX = "^$|^(0|\\+84)[0-9]{9}$";
  static final String MESSAGE = "Số điện thoại gồm 10 chữ số bắt đầu bằng 0, hoặc +84 kèm 9 chữ số";

  private PhoneFormat() {}
}
