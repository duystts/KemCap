package com.englishplatform.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.catalog.CatalogEvents.EnrollmentCreated;
import com.englishplatform.catalog.CatalogEvents.StudentTeacherChanged;
import com.englishplatform.catalog.CatalogEvents.TeacherReassigned;
import com.englishplatform.catalog.internal.course.CatalogItemStatus;
import com.englishplatform.catalog.internal.course.CourseService;
import com.englishplatform.identity.Role;
import com.englishplatform.support.ApiTestSupport;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

/**
 * NFR-REL-08: ghi danh tự đăng ký chưa có giáo viên phát {@code EnrollmentCreated(teacherId =
 * null)}; phân công lần đầu phát {@code TeacherReassigned(fromTeacherId = null)} và {@code
 * StudentTeacherChanged(fromTeacherId = null)}. Mọi listener ở billing, scheduling, notification
 * chạy xong không lỗi (publication được xóa khi hoàn tất — {@code completion-mode: delete}).
 */
@RecordApplicationEvents
class TeacherReassignedNullFromIT extends ApiTestSupport {

  @Autowired CourseService courseService;
  @Autowired JdbcTemplate jdbc;
  @Autowired ApplicationEvents events;

  private UUID openPackage() {
    UUID courseId =
        courseService
            .createCourse("Khóa " + UUID.randomUUID().toString().substring(0, 8), null)
            .getId();
    CourseService.PackageSpec spec = new CourseService.PackageSpec("Gói", 6, 45, 60, 900_000);
    UUID id = courseService.createPackage(courseId, spec).getId();
    courseService.updatePackage(id, spec, CatalogItemStatus.ACTIVE, true);
    return id;
  }

  private void awaitPublicationsDone(UUID studentId) {
    await()
        .atMost(Duration.ofSeconds(15))
        .untilAsserted(
            () ->
                assertThat(
                        jdbc.queryForObject(
                            "select count(*) from event_publication where serialized_event like ?",
                            Long.class,
                            "%" + studentId + "%"))
                    .isZero());
  }

  @Test
  void nullTeacherEventsAreHandledByEveryListener() throws Exception {
    TestUser admin = user(Role.ADMIN);
    TestUser teacher = user(Role.TEACHER);
    TestUser prospect = createProspect();

    UUID enrollmentId =
        UUID.fromString(
            read(
                call(
                        post("/api/v1/me/enrollments"),
                        prospect,
                        "{\"packageId\":\"" + openPackage() + "\"}")
                    .andExpect(status().isCreated()),
                "$.id"));
    awaitPublicationsDone(prospect.id());

    call(
            put("/api/v1/students/" + prospect.id() + "/teacher"),
            admin,
            "{\"teacherId\":\"" + teacher.id() + "\"}")
        .andExpect(status().isOk());
    awaitPublicationsDone(prospect.id());

    assertThat(events.stream(EnrollmentCreated.class))
        .contains(new EnrollmentCreated(enrollmentId, prospect.id(), null, 900_000L));
    assertThat(events.stream(TeacherReassigned.class))
        .filteredOn(e -> e.enrollmentId().equals(enrollmentId))
        .singleElement()
        .satisfies(
            e -> {
              assertThat(e.fromTeacherId()).isNull();
              assertThat(e.toTeacherId()).isEqualTo(teacher.id());
            });
    assertThat(events.stream(StudentTeacherChanged.class))
        .filteredOn(e -> e.studentId().equals(prospect.id()))
        .singleElement()
        .satisfies(e -> assertThat(e.fromTeacherId()).isNull());

    // listener notification chạy được với from = null: báo học viên và giáo viên mới
    await()
        .atMost(Duration.ofSeconds(10))
        .until(
            () ->
                jdbc.queryForObject(
                        "select count(*) from notification where type = 'TEACHER_REASSIGNED'"
                            + " and user_id in (?, ?)",
                        Long.class,
                        prospect.id(),
                        teacher.id())
                    == 2);
  }
}
