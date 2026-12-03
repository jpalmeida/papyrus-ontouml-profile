package org.example.ontouml.validation.core;

import java.util.LinkedHashSet;

import org.eclipse.emf.ecore.EAnnotation;
import org.eclipse.emf.ecore.EClass;
import org.eclipse.emf.ecore.EClassifier;
import org.eclipse.emf.ecore.EEnum;
import org.eclipse.emf.ecore.EEnumLiteral;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EOperation;
import org.eclipse.emf.ecore.EPackage;
import org.eclipse.emf.ecore.EParameter;
import org.eclipse.emf.ecore.EStructuralFeature;
import org.eclipse.emf.ecore.EcoreFactory;
import org.eclipse.ocl.Environment;
import org.eclipse.ocl.EvaluationEnvironment;
import org.eclipse.ocl.ecore.CallOperationAction;
import org.eclipse.ocl.ecore.Constraint;
import org.eclipse.ocl.ecore.EcoreEnvironment;
import org.eclipse.ocl.ecore.EcoreEnvironmentFactory;
import org.eclipse.ocl.ecore.EcoreEvaluationEnvironment;
import org.eclipse.ocl.ecore.SendSignalAction;

/**
 * A Classic OCL environment in which every OntoUML class stereotype application has the operation
 * {@code effectiveRestrictedTo() : Set(OntologicalNature)}, answered by the shared resolver. The
 * OCL rules read natures through it, so OCL and EVL see the same values and nothing is written into
 * the model.
 */
final class ResolverOclEnvironmentFactory extends EcoreEnvironmentFactory {
    static final String OPERATION = "effectiveRestrictedTo";
    private static final String SOURCE = "org.example.ontouml/resolver";

    private final NatureResolver resolver;
    private final EClass classStereotype;
    private final EEnum natures;

    ResolverOclEnvironmentFactory(EPackage.Registry registry, NatureResolver resolver, EClass classStereotype,
            EEnum natures) {
        super(registry);
        this.resolver = resolver;
        this.classStereotype = classStereotype;
        this.natures = natures;
    }

    @Override
    public Environment<EPackage, EClassifier, EOperation, EStructuralFeature, EEnumLiteral, EParameter, EObject,
            CallOperationAction, SendSignalAction, Constraint, EClass, EObject> createEnvironment() {
        var environment = new ResolverEnvironment(getEPackageRegistry());
        environment.setFactory(this);
        environment.defineEffectiveRestrictedTo(classStereotype, natures);
        return environment;
    }

    @Override
    public Environment<EPackage, EClassifier, EOperation, EStructuralFeature, EEnumLiteral, EParameter, EObject,
            CallOperationAction, SendSignalAction, Constraint, EClass, EObject> createEnvironment(
            Environment<EPackage, EClassifier, EOperation, EStructuralFeature, EEnumLiteral, EParameter, EObject,
                    CallOperationAction, SendSignalAction, Constraint, EClass, EObject> parent) {
        var environment = new ResolverEnvironment(parent);
        environment.setFactory(this);
        return environment;
    }

    @Override
    public EvaluationEnvironment<EClassifier, EOperation, EStructuralFeature, EClass, EObject>
            createEvaluationEnvironment() {
        return new ResolverEvaluationEnvironment(this, resolver);
    }

    @Override
    public EvaluationEnvironment<EClassifier, EOperation, EStructuralFeature, EClass, EObject>
            createEvaluationEnvironment(
            EvaluationEnvironment<EClassifier, EOperation, EStructuralFeature, EClass, EObject> parent) {
        return new ResolverEvaluationEnvironment(parent, resolver);
    }

    private static final class ResolverEnvironment extends EcoreEnvironment {
        ResolverEnvironment(EPackage.Registry registry) {
            super(registry);
        }

        ResolverEnvironment(Environment<EPackage, EClassifier, EOperation, EStructuralFeature, EEnumLiteral,
                EParameter, EObject, CallOperationAction, SendSignalAction, Constraint, EClass, EObject> parent) {
            super(parent);
        }

        @Override
        protected void setFactory(org.eclipse.ocl.EnvironmentFactory<EPackage, EClassifier, EOperation,
                EStructuralFeature, EEnumLiteral, EParameter, EObject, CallOperationAction, SendSignalAction,
                Constraint, EClass, EObject> factory) {
            super.setFactory(factory);
        }

        void defineEffectiveRestrictedTo(EClass owner, EEnum natures) {
            EOperation operation = EcoreFactory.eINSTANCE.createEOperation();
            operation.setName(OPERATION);
            operation.setEType(natures);
            operation.setLowerBound(0);
            operation.setUpperBound(-1);
            operation.setUnique(true);
            operation.setOrdered(false);
            EAnnotation annotation = EcoreFactory.eINSTANCE.createEAnnotation();
            annotation.setSource(SOURCE);
            operation.getEAnnotations().add(annotation);
            addHelperOperation(owner, operation);
        }
    }

    private static final class ResolverEvaluationEnvironment extends EcoreEvaluationEnvironment {
        private final NatureResolver resolver;

        ResolverEvaluationEnvironment(EcoreEnvironmentFactory factory, NatureResolver resolver) {
            super(factory);
            this.resolver = resolver;
        }

        ResolverEvaluationEnvironment(
                EvaluationEnvironment<EClassifier, EOperation, EStructuralFeature, EClass, EObject> parent,
                NatureResolver resolver) {
            super(parent);
            this.resolver = resolver;
        }

        @Override
        public Object callOperation(EOperation operation, int opcode, Object source, Object[] args) {
            if (operation.getEAnnotation(SOURCE) == null) {
                return super.callOperation(operation, opcode, source, args);
            }
            if (OPERATION.equals(operation.getName()) && source instanceof EObject application) {
                return new LinkedHashSet<>(resolver.effectiveRestrictedTo(application));
            }
            throw new UnsupportedOperationException(operation.getName());
        }
    }
}
