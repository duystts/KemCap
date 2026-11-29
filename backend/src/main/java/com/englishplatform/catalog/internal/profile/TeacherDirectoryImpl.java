package com.englishplatform.catalog.internal.profile;

import com.englishplatform.catalog.TeacherDirectory;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cài đặt {@link TeacherDirectory} trên {@code teacher_profile}. */
@Service
class TeacherDirectoryImpl implements TeacherDirectory {

  private final TeacherProfileRepository teacherProfiles;

  TeacherDirectoryImpl(TeacherProfileRepository teacherProfiles) {
    this.teacherProfiles = teacherProfiles;
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<String> meetingUrl(UUID teacherId) {
    return teacherProfiles.findById(teacherId).map(TeacherProfile::getMeetingUrl);
  }
}
