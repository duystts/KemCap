import 'package:material_ui/material_ui.dart';
import 'widgets/assignments_section.dart';
import 'widgets/learning_path_section.dart';
import 'widgets/progress_proficiency_section.dart';

/// Tab Lộ trình & Học tập của học viên (MOB-09).
class StudentLearningTab extends StatelessWidget {
  const StudentLearningTab({super.key});

  @override
  Widget build(BuildContext context) {
    return DefaultTabController(
      length: 3,
      child: Scaffold(
        appBar: AppBar(
          title: const Text('Học tập'),
          bottom: const TabBar(
            // Cuộn ngang để tên tab dài không bị cắt trên màn hình hẹp.
            isScrollable: true,
            tabAlignment: TabAlignment.center,
            tabs: [
              Tab(text: 'Lộ trình'),
              Tab(text: 'Tiến độ & Năng lực'),
              Tab(text: 'Bài tập'),
            ],
          ),
        ),
        body: const TabBarView(
          children: [
            LearningPathSection(),
            ProgressProficiencySection(),
            AssignmentsSection(),
          ],
        ),
      ),
    );
  }
}
