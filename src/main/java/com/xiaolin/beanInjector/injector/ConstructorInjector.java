package com.xiaolin.beanInjector.injector;

import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.psi.JavaPsiFacade;
import com.intellij.psi.PsiAnnotation;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiElementFactory;
import com.intellij.psi.PsiField;
import com.intellij.psi.PsiMethod;
import com.intellij.psi.PsiModifierList;
import com.intellij.psi.PsiParameter;
import com.intellij.psi.codeStyle.CodeStyleManager;
import com.xiaolin.beanInjector.model.BeanInfo;
import com.xiaolin.beanInjector.util.PsiUtil;

public class ConstructorInjector {

    private static final String REQUIRED_ARGS_CONSTRUCTOR = "lombok.RequiredArgsConstructor";
    private static final String QUALIFIER_ANNOTATION = "org.springframework.beans.factory.annotation.Qualifier";

    /** Lombok @RequiredArgsConstructor 方式 — 字段上的 @Qualifier 由 Lombok 复制到构造器参数 */
    public static void injectLombok(Project project, Editor editor, PsiClass psiClass, BeanInfo beanInfo) {
        WriteCommandAction.runWriteCommandAction(project, () -> {
            String fieldName = PsiUtil.resolveUniqueFieldName(psiClass, beanInfo.getFieldName(), beanInfo.getInjectionTypeQualifiedName());
            if (fieldName == null) return;

            PsiElementFactory factory = JavaPsiFacade.getElementFactory(project);
            PsiField field = createFinalField(factory, psiClass, beanInfo, fieldName, true);
            if (field == null) return;

            PsiUtil.insertAtCursor(psiClass, field, editor);
            addRequiredArgsConstructor(psiClass, factory);

            PsiUtil.addImportIfNecessary(psiClass, beanInfo.getInjectionTypeQualifiedName(), project);
            PsiUtil.addImportIfNecessary(psiClass, REQUIRED_ARGS_CONSTRUCTOR, project);
            if (beanInfo.requiresQualifier()) {
                PsiUtil.addImportIfNecessary(psiClass, QUALIFIER_ANNOTATION, project);
            }
            CodeStyleManager.getInstance(project).reformat(psiClass);
            PsiField refreshed = psiClass.findFieldByName(fieldName, false);
            if (refreshed != null) {
                editor.getCaretModel().moveToOffset(refreshed.getTextRange().getEndOffset());
            }
        });
    }

    /**
     * 显式构造函数注入 — @Qualifier 仅添加在构造函数参数上，字段保持 clean
     */
    public static void injectExplicitConstructor(Project project, Editor editor, PsiClass psiClass, BeanInfo beanInfo) {
        WriteCommandAction.runWriteCommandAction(project, () -> {
            String fieldName = PsiUtil.resolveUniqueFieldName(psiClass, beanInfo.getFieldName(), beanInfo.getInjectionTypeQualifiedName());
            if (fieldName == null) return;

            PsiElementFactory factory = JavaPsiFacade.getElementFactory(project);

            // 字段不加 @Qualifier（false）
            PsiField field = createFinalField(factory, psiClass, beanInfo, fieldName, false);
            if (field == null) return;
            PsiUtil.insertAtCursor(psiClass, field, editor);

            PsiMethod existingCtor = findExistingConstructor(psiClass);
            if (existingCtor != null) {
                mergeIntoConstructor(factory, existingCtor, beanInfo, fieldName);
            } else {
                PsiMethod ctor = createConstructor(factory, psiClass, beanInfo, fieldName);
                if (ctor != null) {
                    PsiElement next = field.getNextSibling();
                    if (next != null) psiClass.addBefore(ctor, next);
                    else psiClass.add(ctor);
                }
            }

            PsiUtil.addImportIfNecessary(psiClass, beanInfo.getInjectionTypeQualifiedName(), project);
            if (beanInfo.requiresQualifier()) {
                PsiUtil.addImportIfNecessary(psiClass, QUALIFIER_ANNOTATION, project);
            }
            CodeStyleManager.getInstance(project).reformat(psiClass);
            PsiField refreshed = psiClass.findFieldByName(fieldName, false);
            if (refreshed != null) {
                editor.getCaretModel().moveToOffset(refreshed.getTextRange().getEndOffset());
            }
        });
    }

    // ======================== 构造函数合并 ========================

    /** 找到类中已存在的非默认构造函数（或任意 public 构造函数） */
    private static PsiMethod findExistingConstructor(PsiClass psiClass) {
        for (PsiMethod method : psiClass.getMethods()) {
            if (method.isConstructor() && !isDefaultOrEmptyConstructor(method)) {
                return method;
            }
        }
        // 如果只有无参构造，也返回它
        for (PsiMethod method : psiClass.getConstructors()) {
            return method; // 返回第一个构造函数
        }
        return null;
    }

    /** 判断是否是无参且方法体为空（或仅有 super() 调用）的默认构造函数 */
    private static boolean isDefaultOrEmptyConstructor(PsiMethod ctor) {
        if (ctor.getParameterList().getParametersCount() > 0) return false;
        PsiElement body = ctor.getBody();
        if (body == null) return true;
        String text = body.getText().trim();
        return text.equals("{}") || text.equals("{ }") || text.equals("{super();}");
    }

    /**
     * 将新依赖参数合并到已有构造函数中
     */
    private static void mergeIntoConstructor(PsiElementFactory factory, PsiMethod ctor,
                                             BeanInfo beanInfo, String fieldName) {
        // 检查同名参数是否已存在
        for (PsiParameter p : ctor.getParameterList().getParameters()) {
            if (fieldName.equals(p.getName())) return; // already exists, skip
        }
        String qualifier = beanInfo.requiresQualifier()
            ? "@Qualifier(\"" + beanInfo.getQualifierValue() + "\") " : "";
        String paramText = qualifier + beanInfo.getInjectionTypeSimpleName() + " " + fieldName;
        try {
            ctor.getParameterList().add(factory.createParameterFromText(paramText, ctor));
        } catch (Exception ignored) {
        }

        // 在构造函数体末尾添加赋值语句
        PsiElement body = ctor.getBody();
        if (body != null) {
            String stmtText = "this." + fieldName + " = " + fieldName + ";";
            try {
                body.add(factory.createStatementFromText(stmtText, ctor));
            } catch (Exception ignored) {
            }
        }
    }

    // ======================== PSI 创建 ========================

    private static PsiField createFinalField(PsiElementFactory factory, PsiClass context,
                                             BeanInfo beanInfo, String fieldName, boolean addQualifier) {
        StringBuilder text = new StringBuilder();
        if (addQualifier && beanInfo.requiresQualifier()) {
            text.append("@Qualifier(\"").append(beanInfo.getQualifierValue()).append("\") ");
        }
        text.append("private final ").append(beanInfo.getInjectionTypeSimpleName())
            .append(" ").append(fieldName).append(";");
        try {
            return factory.createFieldFromText(text.toString(), context);
        } catch (Exception e) {
            return null;
        }
    }

    private static PsiMethod createConstructor(PsiElementFactory factory, PsiClass context,
                                               BeanInfo beanInfo, String fieldName) {
        String className = context.getName();
        if (className == null) return null;
        String typeName = beanInfo.getInjectionTypeSimpleName();
        String qualifier = beanInfo.requiresQualifier()
            ? "@Qualifier(\"" + beanInfo.getQualifierValue() + "\") " : "";
        String text = "public " + className + "(" + qualifier + typeName + " " + fieldName + ") {\n"
                    + "    this." + fieldName + " = " + fieldName + ";\n"
                    + "}";
        try {
            return factory.createMethodFromText(text, context);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 在类上添加 @RequiredArgsConstructor 注解（短名，独占一行）
     */
    private static void addRequiredArgsConstructor(PsiClass psiClass, PsiElementFactory factory) {
        PsiModifierList ml = psiClass.getModifierList();
        if (ml == null || ml.findAnnotation(REQUIRED_ARGS_CONSTRUCTOR) != null) return;
        try {
            PsiAnnotation annotation = factory.createAnnotationFromText(
                "@RequiredArgsConstructor", psiClass);
            PsiElement first = ml.getFirstChild();
            if (first != null) {
                ml.addBefore(annotation, first);
            } else {
                ml.add(annotation);
            }
        } catch (Exception ignored) {
        }
    }

}
