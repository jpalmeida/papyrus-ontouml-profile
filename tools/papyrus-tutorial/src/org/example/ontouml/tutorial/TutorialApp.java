package org.example.ontouml.tutorial;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.equinox.app.IApplication;
import org.eclipse.equinox.app.IApplicationContext;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.widgets.Display;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.application.IWorkbenchConfigurer;
import org.eclipse.ui.application.IWorkbenchWindowConfigurer;
import org.eclipse.ui.application.WorkbenchAdvisor;
import org.eclipse.ui.application.WorkbenchWindowAdvisor;
import org.eclipse.ui.ide.IDE;

/**
 * Carries out the steps of docs/TUTORIAL.md in Papyrus and saves a screenshot after each.
 *
 * <pre>-application org.example.ontouml.tutorial.app REPO OUTPUT_DIR</pre>
 */
public class TutorialApp implements IApplication {
    @Override
    public Object start(IApplicationContext context) throws Exception {
        List<String> args = Arrays.asList((String[]) context.getArguments().get(IApplicationContext.APPLICATION_ARGS));
        Path repo = Path.of(args.get(0));
        Path output = Path.of(args.get(1));
        Display display = PlatformUI.createDisplay();
        Thread watchdog = new Thread(() -> {
            try {
                Thread.sleep(8 * 60_000);
                System.out.println("FAILED timeout");
                Runtime.getRuntime().halt(0);
            } catch (InterruptedException e) {
                // finished in time
            }
        });
        watchdog.setDaemon(true);
        watchdog.start();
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
                configurer.setInitialSize(new Point(1280, 900));
                configurer.setShowCoolBar(true);
                configurer.setShowStatusLine(true);
                configurer.setTitle("Papyrus");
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
                        Tutorial tutorial = new Tutorial(display, repo, output);
                        tutorial.run();
                    } catch (Throwable e) {
                        System.out.println("FAILED " + e);
                        e.printStackTrace(System.out);
                    } finally {
                        var window = PlatformUI.getWorkbench().getActiveWorkbenchWindow();
                        if (window != null && window.getActivePage() != null) {
                            window.getActivePage().closeAllEditors(false);
                        }
                        PlatformUI.getWorkbench().close();
                    }
                });
            }
        });
        display.dispose();
        return IApplication.EXIT_OK;
    }

    @Override
    public void stop() {
    }
}
