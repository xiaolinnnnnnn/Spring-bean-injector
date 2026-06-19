package com.xiaolin.beanInjector.injector;

import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.psi.JavaPsiFacade;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiElementFactory;
import com.intellij.psi.PsiField;
import com.intellij.psi.codeStyle.CodeStyleManager;
import com.intellij.psi.search.GlobalSearchScope;
import com.xiaolin.beanInjector.model.BeanInfo;
import com.xiaolin.beanInjector.util.PsiUtil;

public class FieldInjector {

    private static final String AUTOWIRED_ANNOTATION = "org.springframework.beans.factory.annotation.Autowired";
    private static final String RESOURCE_JAVAX = "javax.annotation.Resource";
    private static final String RESOURCE_JAKARTA = "jakarta.annotation.Resource";

    /** 探测 classpath 上可用的 @Resource 实现 */
    private static String resolveResourceAnnotation(Project project) {
        if (JavaPsiFacade.getInstance(project)
                .findClass(RESOURCE_JAKARTA, GlobalSearchScope.allScope(project)) != null) {
            return RESOURCE_JAKARTA;
        }
        return RESOURCE_JAVAX;
    }
    private static final String QUALIFIER_ANNOTATION = "org.springframework.beans.factory.annotation.Qualifier";

    public static void injectField(Project project, Editor editor, PsiClass psiClass, BeanInfo beanInfo) {
        injectFieldInternal(project, editor, psiClass, beanInfo, true);
    }

    public static void injectFieldWithResource(Project project, Editor editor, PsiClass psiClass, BeanInfo beanInfo) {
        injectFieldInternal(project, editor, psiClass, beanInfo, false);
    }

    private static void injectFieldInternal(Project project, Editor editor, PsiClass psiClass,
                                            BeanInfo beanInfo, boolean useAutowired) {
        WriteCommandAction.runWriteCommandAction(project, () -> {
            String fieldName = PsiUtil.resolveUniqueFieldName(psiClass, beanInfo.getFieldName(), beanInfo.getInjectionTypeQualifiedName());
            if (fieldName == null) return;

            PsiElementFactory factory = JavaPsiFacade.getElementFactory(project);
            PsiField field = createField(factory, psiClass, beanInfo, fieldName, useAutowired);
            if (field == null) return;

            PsiUtil.insertAtCursor(psiClass, field, editor);

            PsiUtil.addImportIfNecessary(psiClass, beanInfo.getInjectionTypeQualifiedName(), project);
            if (useAutowired) {
                PsiUtil.addImportIfNecessary(psiClass, AUTOWIRED_ANNOTATION, project);
                if (beanInfo.requiresQualifier()) {
                    PsiUtil.addImportIfNecessary(psiClass, QUALIFIER_ANNOTATION, project);
                }
            } else {
                String resourceAnno = resolveResourceAnnotation(project);
                PsiUtil.addImportIfNecessary(psiClass, resourceAnno, project);
            }
            CodeStyleManager.getInstance(project).reformat(psiClass);
            PsiField refreshed = psiClass.findFieldByName(fieldName, false);
            if (refreshed != null) {
                editor.getCaretModel().moveToOffset(refreshed.getTextRange().getEndOffset());
            }
        });
    }

    private static PsiField createField(PsiElementFactory factory, PsiClass context,
                                        BeanInfo beanInfo, String fieldName, boolean useAutowired) {
        StringBuilder text = new StringBuilder();
        if (useAutowired) {
            text.append("@Autowired\n");
            if (beanInfo.requiresQualifier()) {
                text.append("@Qualifier(\"").append(beanInfo.getQualifierValue()).append("\")\n");
            }
        } else {
            if (beanInfo.requiresQualifier()) {
                text.append("@Resource(name = \"").append(beanInfo.getQualifierValue()).append("\")\n");
            } else {
                text.append("@Resource\n");
            }
        }
        text.append("private ").append(beanInfo.getInjectionTypeSimpleName())
            .append(" ").append(fieldName).append(";");
        try {
            return factory.createFieldFromText(text.toString(), context);
        } catch (Exception e) {
            return null;
        }
    }
}
