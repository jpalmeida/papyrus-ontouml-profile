package org.example.ontouml.validation.papyrus.tests;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.equinox.app.IApplication;
import org.eclipse.equinox.app.IApplicationContext;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.application.IWorkbenchConfigurer;
import org.eclipse.ui.application.IWorkbenchWindowConfigurer;
import org.eclipse.ui.application.WorkbenchAdvisor;
import org.eclipse.ui.application.WorkbenchWindowAdvisor;
import org.eclipse.ui.ide.IDE;

/**
 * Runs the acceptance tests in a real Papyrus workbench, then closes it.
 *
 * <pre>-application org.example.ontouml.validation.papyrus.tests.app -repo DIR -report FILE
 *     [-suite validation|coloring] [-only AT-03,AT-04]</pre>
 */
public class TestApp implements IApplication {
    private static final long TEST_TIMEOUT_MS = 180_000;

    private final List<String> report = new ArrayList<>();
    private volatile String running = "setup";
    private volatile long deadline;
    private Path reportFile;
    private int failures;

    @Override
    public Object start(IApplicationContext context) throws Exception {
        var args = Arrays.asList((String[]) context.getArguments().get(IApplicationContext.APPLICATION_ARGS));
        Path repo = Path.of(arg(args, "-repo", null));
        reportFile = Path.of(arg(args, "-report", "acceptance.txt"));
        String only = arg(args, "-only", "");
        String suite = arg(args, "-suite", "validation");
        Display display = PlatformUI.createDisplay();
        startWatchdog(display);
        PlatformUI.createAndRunWorkbench(display, new WorkbenchAdvisor() {
            @Override
            public void initialize(IWorkbenchConfigurer configurer) {
                IDE.registerAdapters();
                configurer.setSaveAndRestore(false);
            }

            @Override
            public String getInitialWindowPerspectiveId() {
                return "org.eclipse.papyrus.infra.core.perspective";
            }

            @Override
            public WorkbenchWindowAdvisor createWorkbenchWindowAdvisor(IWorkbenchWindowConfigurer configurer) {
                configurer.setInitialSize(new org.eclipse.swt.graphics.Point(1400, 900));
                return new WorkbenchWindowAdvisor(configurer) {
                };
            }

            @Override
            public org.eclipse.core.runtime.IAdaptable getDefaultPageInput() {
                return ResourcesPlugin.getWorkspace().getRoot();
            }

            @Override
            public void postStartup() {
                display.asyncExec(() -> {
                    try {
                        runAll(repo, only, suite);
                    } finally {
                        PlatformUI.getWorkbench().close();
                    }
                });
            }
        });
        display.dispose();
        // The report says whether the tests passed: a non-zero exit would make the launcher open a dialog.
        return IApplication.EXIT_OK;
    }

    @Override
    public void stop() {
        // closes with the workbench
    }

    private static String arg(List<String> args, String name, String fallback) {
        int index = args.indexOf(name);
        if (index < 0 || index + 1 >= args.size()) {
            if (fallback == null) {
                throw new IllegalArgumentException("Missing " + name);
            }
            return fallback;
        }
        return args.get(index + 1);
    }

    private void runAll(Path repo, String only, String suite) {
        Suite tests;
        try {
            Harness harness = new Harness(repo);
            tests = suite.equals("coloring") ? new ColoringTests(harness) : new AcceptanceTests(harness);
            tests.setUp();
        } catch (Throwable exception) {
            record("FAIL setup: " + stackTrace(exception));
            failures++;
            write();
            return;
        }
        var methods = Arrays.stream(tests.getClass().getDeclaredMethods())
                .filter(method -> method.isAnnotationPresent(AcceptanceTests.Test.class))
                .sorted((a, b) -> a.getName().compareTo(b.getName())).toList();
        for (Method method : methods) {
            String id = method.getAnnotation(AcceptanceTests.Test.class).value();
            if (!only.isEmpty() && !Arrays.asList(only.split(",")).contains(id)) {
                continue;
            }
            String name = id + " " + method.getName();
            running = name;
            deadline = System.currentTimeMillis() + TEST_TIMEOUT_MS;
            long start = System.currentTimeMillis();
            try {
                method.invoke(tests);
                record("PASS " + name + " (" + (System.currentTimeMillis() - start) + " ms)" + tests.notes());
            } catch (InvocationTargetException exception) {
                failures++;
                record("FAIL " + name + ": " + stackTrace(exception.getCause()) + tests.notes());
            } catch (Throwable exception) {
                failures++;
                record("FAIL " + name + ": " + stackTrace(exception));
            } finally {
                deadline = 0;
                tests.tearDown();
            }
        }
        write();
    }

    private void record(String line) {
        report.add(line);
        System.out.println(line);
        write();
    }

    private synchronized void write() {
        try {
            Files.writeString(reportFile, String.join("\n", report) + "\n", StandardCharsets.UTF_8);
        } catch (IOException exception) {
            exception.printStackTrace();
        }
    }

    private static String stackTrace(Throwable exception) {
        var out = new StringWriter();
        exception.printStackTrace(new PrintWriter(out));
        return out.toString();
    }

    /** Fails the run, with every thread's stack and the open shells, if a test hangs (e.g. on a dialog). */
    private void startWatchdog(Display display) {
        Thread watchdog = new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(2_000);
                } catch (InterruptedException exception) {
                    return;
                }
                if (deadline != 0 && System.currentTimeMillis() > deadline) {
                    var dump = new StringBuilder("HANG " + running + "\nShells:");
                    var listed = new java.util.concurrent.CountDownLatch(1);
                    display.asyncExec(() -> {
                        for (Shell shell : display.getShells()) {
                            dump.append("\n  ").append(shell.getText()).append(" visible=").append(shell.isVisible())
                                    .append(" data=").append(shell.getData());
                        }
                        listed.countDown();
                    });
                    try {
                        listed.await(5, java.util.concurrent.TimeUnit.SECONDS);
                    } catch (InterruptedException exception) {
                        return;
                    }
                    for (Map.Entry<Thread, StackTraceElement[]> entry : Thread.getAllStackTraces().entrySet()) {
                        dump.append("\n\"").append(entry.getKey().getName()).append("\"");
                        for (StackTraceElement element : entry.getValue()) {
                            dump.append("\n    at ").append(element);
                        }
                    }
                    record("FAIL " + dump);
                    Runtime.getRuntime().halt(0);
                }
            }
        }, "acceptance-watchdog");
        watchdog.setDaemon(true);
        watchdog.start();
    }
}
