package org.example.ontouml.coloring.papyrus;

import java.util.List;
import java.util.Objects;

import org.eclipse.emf.ecore.EAnnotation;
import org.eclipse.emf.ecore.EStructuralFeature;
import org.eclipse.gmf.runtime.notation.NotationPackage;
import org.eclipse.gmf.runtime.notation.Shape;
import org.eclipse.papyrus.infra.gmfdiag.css.notation.CSSAnnotations;
import org.eclipse.papyrus.infra.gmfdiag.css.notation.ForceValueHelper;
import org.eclipse.papyrus.infra.gmfdiag.css.resource.CSSNotationResource;
import org.example.ontouml.coloring.ClassColors.Rgb;

/**
 * Writes a solid scheme fill on a class shape: the fill color, no gradient and no transparency.
 * Papyrus CSS applies only to values left at their defaults, so where the scheme's value is the
 * default (white, no gradient, opaque) the value is also marked as forced, as Papyrus does when a
 * modeler sets it by hand. Nothing else of the shape is touched. Also used by
 * tools/papyrus-render to color the specification's example figures.
 */
public final class Painter {
    static final EStructuralFeature FILL = NotationPackage.Literals.FILL_STYLE__FILL_COLOR;
    static final EStructuralFeature GRADIENT = NotationPackage.Literals.FILL_STYLE__GRADIENT;
    static final EStructuralFeature TRANSPARENCY = NotationPackage.Literals.FILL_STYLE__TRANSPARENCY;

    private Painter() {
    }

    private static List<Object[]> wanted(Rgb color) {
        return List.of(new Object[] { FILL, color.notationValue() }, new Object[] { GRADIENT, null },
                new Object[] { TRANSPARENCY, 0 });
    }

    /** Whether the shape already shows the color as a solid fill that CSS cannot override. */
    static boolean upToDate(Shape shape, Rgb color) {
        for (Object[] entry : wanted(color)) {
            if (!holds(shape, (EStructuralFeature) entry[0], entry[1])) {
                return false;
            }
        }
        return true;
    }

    public static void paint(Shape shape, Rgb color) {
        for (Object[] entry : wanted(color)) {
            EStructuralFeature feature = (EStructuralFeature) entry[0];
            Object value = entry[1];
            if (holds(shape, feature, value)) {
                continue;
            }
            if (Objects.equals(value, feature.getDefaultValue())) {
                if (shape.eIsSet(feature)) {
                    shape.eUnset(feature);
                }
                if (isCss(shape) && !forced(shape, feature)) {
                    ForceValueHelper.setValue(shape, feature, value);
                }
            } else {
                shape.eSet(feature, value);
            }
        }
    }

    private static boolean holds(Shape shape, EStructuralFeature feature, Object value) {
        if (Objects.equals(value, feature.getDefaultValue())) {
            return !shape.eIsSet(feature) && (!isCss(shape) || forced(shape, feature));
        }
        // A non-default stored value always wins over CSS.
        return shape.eIsSet(feature) && Objects.equals(value, shape.eGet(feature));
    }

    private static boolean isCss(Shape shape) {
        return shape.getDiagram() != null && CSSNotationResource.isCSSEnabled(shape.eResource());
    }

    private static boolean forced(Shape shape, EStructuralFeature feature) {
        EAnnotation annotation = shape.getEAnnotation(CSSAnnotations.CSS_FORCE_VALUE);
        return annotation != null && annotation.getDetails().containsKey(feature.getName());
    }

    /** The fill the shape shows now, CSS included. */
    static Rgb shown(Shape shape) {
        return Rgb.fromNotationValue(shape.getFillColor());
    }
}
