package org.example.ontouml.coloring.papyrus;

import org.eclipse.core.commands.AbstractHandler;
import org.eclipse.core.commands.ExecutionEvent;
import org.eclipse.core.expressions.IEvaluationContext;
import org.eclipse.papyrus.infra.core.services.ServiceException;
import org.eclipse.papyrus.infra.core.services.ServicesRegistry;
import org.eclipse.ui.IEditorPart;
import org.eclipse.ui.ISources;
import org.eclipse.ui.handlers.HandlerUtil;

/** The OntoUML menu commands, acting on the active Papyrus editor's model. */
public abstract class ColoringHandler extends AbstractHandler {
    static ColoringService service(IEditorPart editor) {
        ServicesRegistry registry = editor == null ? null : editor.getAdapter(ServicesRegistry.class);
        if (registry == null) {
            return null;
        }
        try {
            return registry.getService(ColoringService.class);
        } catch (ServiceException exception) {
            return null;
        }
    }

    @Override
    public Object execute(ExecutionEvent event) {
        ColoringService service = service(HandlerUtil.getActiveEditor(event));
        if (service != null) {
            run(service);
        }
        return null;
    }

    @Override
    public void setEnabled(Object evaluationContext) {
        ColoringService service = null;
        if (evaluationContext instanceof IEvaluationContext context
                && context.getVariable(ISources.ACTIVE_EDITOR_NAME) instanceof IEditorPart editor) {
            service = service(editor);
        }
        setBaseEnabled(service != null && service.isOntoUmlModel() && enabledFor(service));
    }

    abstract void run(ColoringService service);

    abstract boolean enabledFor(ColoringService service);

    /** Enable OntoUML class coloring. */
    public static class Enable extends ColoringHandler {
        @Override
        void run(ColoringService service) {
            service.enable();
        }

        @Override
        boolean enabledFor(ColoringService service) {
            return !service.isEnabled();
        }
    }

    /** Disable OntoUML class coloring. */
    public static class Disable extends ColoringHandler {
        @Override
        void run(ColoringService service) {
            service.disable();
        }

        @Override
        boolean enabledFor(ColoringService service) {
            return service.isEnabled();
        }
    }

    /** Apply OntoUML colors to existing diagrams. */
    public static class Apply extends ColoringHandler {
        @Override
        void run(ColoringService service) {
            service.applyToExistingDiagrams();
        }

        @Override
        boolean enabledFor(ColoringService service) {
            return service.isEnabled();
        }
    }
}
