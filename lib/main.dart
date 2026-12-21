import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';
import 'src/provider/prompter_provider.dart';
import 'src/ui/prompter_home_page.dart';

void main() {
  runApp(
    ChangeNotifierProvider(
      create: (_) => PrompterProvider(),
      child: const VirtualPrompterApp(),
    ),
  );
}

class VirtualPrompterApp extends StatelessWidget {
  const VirtualPrompterApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'Virtual Prompter',
      theme: ThemeData.dark(useMaterial3: true).copyWith(
        colorScheme: ColorScheme.fromSeed(
          seedColor: Colors.teal,
          brightness: Brightness.dark,
        ),
      ),
      home: const PrompterHomePage(),
    );
  }
}
