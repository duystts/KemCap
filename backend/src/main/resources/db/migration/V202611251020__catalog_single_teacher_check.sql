-- 002 U10 (R-22, FR-S32): mỗi học viên một giáo viên phụ trách cho mọi ghi danh chưa hủy.
-- Bất biến kiểm ở EnrollmentService; migration này chỉ chặn dữ liệu cũ vi phạm để xử lý tay
-- (đổi giáo viên hoặc hủy ghi danh thừa) trước khi chạy lại. Không sửa dữ liệu tự động.
DO
$$
DECLARE
  offenders TEXT;
  offender_count INT;
BEGIN
  SELECT count(*), string_agg(student_id::text, ', ' ORDER BY student_id)
  INTO offender_count, offenders
  FROM (SELECT student_id
        FROM enrollment
        WHERE status <> 'CANCELLED'
        GROUP BY student_id
        -- hai giáo viên khác nhau, hoặc lẫn ghi danh có và chưa có giáo viên (cùng null mới hợp lệ)
        HAVING count(DISTINCT teacher_id) > 1
            OR (count(teacher_id) > 0 AND count(teacher_id) < count(*))) t;

  IF offender_count > 0 THEN
    RAISE EXCEPTION
      'U10/R-22: % học viên có hơn một giáo viên trên ghi danh chưa hủy (student_id: %). Hãy đổi giáo viên cho học viên hoặc hủy ghi danh thừa rồi chạy lại migration.',
      offender_count, offenders;
  END IF;
END
$$;
