package com.englishplatform.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.catalog.internal.course.CatalogItemStatus;
import com.englishplatform.catalog.internal.course.Course;
import com.englishplatform.catalog.internal.course.CoursePackage;
import com.englishplatform.catalog.internal.course.CourseService;
import com.englishplatform.support.ApiTestSupport;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/** Endpoint công khai {@code GET /api/v1/public/offerings} cho trang giới thiệu. */
class PublicOfferingIT extends ApiTestSupport {

  @Autowired CourseService courseService;

  @Test
  void returnsOnlyActiveCoursesAndOpenPackagesWithoutOpeningSession() throws Exception {
    String suffix = UUID.randomUUID().toString().substring(0, 8);
    Course activeCourse = courseService.createCourse("Khóa mở " + suffix, "Mô tả ngắn");
    Course inactiveCourse = courseService.createCourse("Khóa ẩn " + suffix, "Đã ngừng");
    courseService.updateCourse(
        inactiveCourse.getId(), inactiveCourse.getName(), "Đã ngừng", CatalogItemStatus.INACTIVE);

    CoursePackage openPkg =
        courseService.createPackage(
            activeCourse.getId(),
            new CourseService.PackageSpec("Gói công khai " + suffix, 12, 45, 90, 2_400_000),
            true);
    CoursePackage closedPkg =
        courseService.createPackage(
            activeCourse.getId(),
            new CourseService.PackageSpec("Gói nội bộ " + suffix, 12, 45, 90, 2_000_000),
            false);

    MockHttpServletResponse response =
        mvc.perform(get("/api/v1/public/offerings"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.courses").isArray())
            .andExpect(jsonPath("$.offerings").isArray())
            .andReturn()
            .getResponse();

    assertThat(response.getHeader("Set-Cookie")).isNull();
    String body = response.getContentAsString();
    assertThat(body)
        .contains(activeCourse.getName())
        .doesNotContain(inactiveCourse.getName())
        .contains(openPkg.getId().toString())
        .doesNotContain(closedPkg.getId().toString())
        .doesNotContain("paymentInstructions");
  }

  @Test
  void nonGetRequestsStillRequireAuthentication() throws Exception {
    mvc.perform(post("/api/v1/public/offerings")).andExpect(status().isUnauthorized());
  }
}
