import jadx.api.JadxArgs;
import jadx.api.JadxDecompiler;

import java.io.File;

public class Decompile {
    public static void main(String[] a) throws Exception {
        JadxArgs args = new JadxArgs();
        args.setInputFile(new File(a[0]));
        args.setOutDir(new File(a[1]));
        args.setThreadsCount(Runtime.getRuntime().availableProcessors());
        args.setSkipResources(false);
        args.setShowInconsistentCode(true);
        try (JadxDecompiler jadx = new JadxDecompiler(args)) {
            jadx.load();
            jadx.save();
        }
    }
}
