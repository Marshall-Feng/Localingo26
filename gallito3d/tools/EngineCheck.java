// EngineCheck.java
//
// What this file does: it reads Gallito files with the app's own rig engine (the compiled core module) and prints, for
// every half frame, how many filled shapes the engine draws and the sum of all their path numbers. check_engine.py
// prints the same numbers from the pipeline's Python copy of the engine, so the two can be compared: when they agree,
// the app draws exactly what the pipeline's previews show.
//
// How it fits: check_engine.py --app runs it with the JDK of Android Studio, after building the core module
// (./gradlew --offline :core:compileKotlin, which builds the AI module it reads JSON with), with both modules' classes
// and the Kotlin standard library on the class path:
//   java -cp core/build/classes/kotlin/main:AI_architecture/build/classes/kotlin/main:<kotlin-stdlib.jar>
//        gallito3d/tools/EngineCheck.java file.json ...

import com.localingo.model.app.rig.Pose;
import com.localingo.model.app.rig.RigComp;
import com.localingo.model.app.rig.RigEvaluator;
import com.localingo.model.app.rig.RigFileKt;
import com.localingo.model.app.rig.RigOp;
import com.localingo.model.app.rig.RigPath;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;

public class EngineCheck {
    public static void main(String[] arguments) throws Exception {
        for (String file : arguments) {
            String text = Files.readString(Path.of(file));
            RigComp comp = RigFileKt.readRig(text);
            RigEvaluator evaluator = new RigEvaluator(comp);
            double frames = comp.getFrames();
            StringBuilder out = new StringBuilder();
            for (double t = 0; t < frames; t += 0.5) {
                List<RigOp> ops = evaluator.frame(t, new Pose(new LinkedHashMap<>()));
                double sum = 0;
                for (RigOp op : ops) {
                    for (RigPath path : op.getPaths()) {
                        for (double number : path.getCoords()) {
                            sum += number;
                        }
                    }
                }
                out.append(String.format("%.1f %d %.2f%n", t, ops.size(), sum));
            }
            System.out.print(out);
        }
    }
}
