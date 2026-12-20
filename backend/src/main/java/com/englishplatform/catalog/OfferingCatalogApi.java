package com.englishplatform.catalog;

import java.util.List;

/** API công khai đọc danh sách gói học đang mở bán cho học viên tự đăng ký. */
public interface OfferingCatalogApi {

  List<OfferingSummary> listOfferings();
}
