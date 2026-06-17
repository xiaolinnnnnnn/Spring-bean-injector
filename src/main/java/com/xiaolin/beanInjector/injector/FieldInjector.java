package com.xiaolin.beanInjector.injector;

import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiDocumentManager;
import com.intellij.psi.codeStyle.CodeStyleManager;
import com.xiaolin.beanInjector.model.BeanInfo;
import com.xiaolin.beanInjector.util.PsiUtil;

/**
 * 字段注入器 - 使用 @Autowired 注解进行字段注入
 */
public class FieldInjector {
    
    private static final String AUTOWIRED_ANNOTATION = "org.springframework.beans.factory.annotation.Autowired";
    private static final String RESOURCE_ANNOTATION = "javax.annotation.Resource";
    private static final String QUALIFIER_ANNOTATION = "org.springframework.beans.factory.annotation.Qualifier";

    /** @Autowired 字段注入 */
    public static void injectField(Project project, Editor editor, PsiClass psiClass, BeanInfo beanInfo) {
        injectFieldInternal(project, editor, psiClass, beanInfo, true);
    }

    /** @Resource 字段注入 */
    public static void injectFieldWithResource(Project project, Editor editor, PsiClass psiClass, BeanInfo beanInfo) {
        injectFieldInternal(project, editor, psiClass, beanInfo, false);
    }

    private static void injectFieldInternal(Project project, Editor editor, PsiClass psiClass, BeanInfo beanInfo, boolean useAutowired) {
        WriteCommandAction.runWriteCommandAction(project, () -> {
            String fieldName = PsiUtil.resolveUniqueFieldName(psiClass, beanInfo.getFieldName(), beanInfo.getInjectionTypeQualifiedName());
            if (fieldName == null) return;

            Document document = editor.getDocument();
            insertFieldAtCaretPosition(editor, psiClass, beanInfo, fieldName, useAutowired);
            PsiDocumentManager.getInstance(project).commitDocument(document);

            CodeStyleManager.getInstance(project).reformat(psiClass);

            PsiUtil.addImportIfNecessary(psiClass, beanInfo.getInjectionTypeQualifiedName(), project);
            PsiUtil.addImportIfNecessary(psiClass, useAutowired ? AUTOWIRED_ANNOTATION : RESOURCE_ANNOTATION, project);
            if (beanInfo.requiresQualifier()) {
                PsiUtil.addImportIfNecessary(psiClass, QUALIFIER_ANNOTATION, project);
            }
        });
    }

    private static void insertFieldAtCaretPosition(Editor editor, PsiClass psiClass, BeanInfo beanInfo, String fieldName, boolean useAutowired) {
        Document document = editor.getDocument();
        int caretLine = editor.getCaretModel().getLogicalPosition().line;
        int classStartOffset = psiClass.getTextRange().getStartOffset();
        int classEndOffset = psiClass.getTextRange().getEndOffset();
        int insertOffset = PsiUtil.calculateInsertOffset(document, caretLine, classStartOffset, classEndOffset);
        String indent = PsiUtil.getLineIndent(document, insertOffset);

        StringBuilder fieldText = new StringBuilder();
        if (useAutowired) {
            fieldText.append(indent).append("@Autowired\n");
        } else {
            fieldText.append(indent).append("@Resource\n");
        }
        if (beanInfo.requiresQualifier()) {
            fieldText.append(indent).append("@Qualifier(\"").append(beanInfo.getQualifierValue()).append("\")\n");
        }
        fieldText.append(indent).append("private ").append(beanInfo.getInjectionTypeSimpleName())
                 .append(" ").append(fieldName).append(";\n");

        document.insertString(insertOffset, fieldText.toString());
    }
}
