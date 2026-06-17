package com.xiaolin.beanInjector.injector;

import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiDocumentManager;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiJavaFile;
import com.intellij.psi.PsiModifierList;
import com.intellij.psi.JavaTokenType;
import com.intellij.psi.codeStyle.CodeStyleManager;
import com.xiaolin.beanInjector.model.BeanInfo;
import com.xiaolin.beanInjector.util.PsiUtil;

/**
 * 构造器注入器 - 使用 Lombok @RequiredArgsConstructor 注解进行构造器注入
 */
public class ConstructorInjector {
    
    private static final String REQUIRED_ARGS_CONSTRUCTOR = "lombok.RequiredArgsConstructor";
    private static final String QUALIFIER_ANNOTATION = "org.springframework.beans.factory.annotation.Qualifier";
    
    public static void injectConstructor(Project project, Editor editor, PsiClass psiClass, BeanInfo beanInfo) {
        WriteCommandAction.runWriteCommandAction(project, () -> {
            // null 表示同名字段且同类型 → 重复注入，跳过
            String fieldName = PsiUtil.resolveUniqueFieldName(psiClass, beanInfo.getFieldName(), beanInfo.getInjectionTypeQualifiedName());
            if (fieldName == null) {
                return;
            }

            Document document = editor.getDocument();
            insertFieldAtCaretPosition(editor, psiClass, beanInfo, fieldName);

            addRequiredArgsConstructorAnnotation(psiClass, project, document);

            PsiDocumentManager.getInstance(project).commitDocument(document);

            PsiUtil.addImportIfNecessary(psiClass, beanInfo.getInjectionTypeQualifiedName(), project);
            PsiUtil.addImportIfNecessary(psiClass, REQUIRED_ARGS_CONSTRUCTOR, project);
            if (beanInfo.requiresQualifier()) {
                PsiUtil.addImportIfNecessary(psiClass, QUALIFIER_ANNOTATION, project);
            }

            CodeStyleManager.getInstance(project).reformat(psiClass);
        });
    }
    
    /**
     * 在光标位置插入字段
     */
    private static void insertFieldAtCaretPosition(Editor editor, PsiClass psiClass, BeanInfo beanInfo, String fieldName) {
        Document document = editor.getDocument();
        int caretLine = editor.getCaretModel().getLogicalPosition().line;

        int classStartOffset = psiClass.getTextRange().getStartOffset();
        int classEndOffset = psiClass.getTextRange().getEndOffset();

        int insertOffset = PsiUtil.calculateInsertOffset(document, caretLine, classStartOffset, classEndOffset);
        String indent = PsiUtil.getLineIndent(document, insertOffset);

        StringBuilder fieldText = new StringBuilder();
        if (beanInfo.requiresQualifier()) {
            fieldText.append(indent).append("@Qualifier(\"").append(beanInfo.getQualifierValue()).append("\")\n");
        }
        fieldText.append(indent).append("private final ").append(beanInfo.getInjectionTypeSimpleName())
                 .append(" ").append(fieldName).append(";\n");

        document.insertString(insertOffset, fieldText.toString());
    }
    
    /**
     * 添加 @RequiredArgsConstructor 注解
     */
    private static void addRequiredArgsConstructorAnnotation(PsiClass psiClass, Project project, Document document) {
        PsiModifierList modifierList = psiClass.getModifierList();
        if (modifierList == null || modifierList.findAnnotation(REQUIRED_ARGS_CONSTRUCTOR) != null) {
            return;
        }

        PsiElement publicKeyword = findPublicKeyword(modifierList);
        int insertOffset = (publicKeyword != null) ? publicKeyword.getTextOffset()
                                                    : psiClass.getTextRange().getStartOffset();

        document.insertString(insertOffset, "@RequiredArgsConstructor\n");
    }
    
    /**
     * 查找修饰符列表中的 public 关键字
     */
    private static PsiElement findPublicKeyword(PsiModifierList modifierList) {
        for (PsiElement child : modifierList.getChildren()) {
            if (child.getNode().getElementType() == JavaTokenType.PUBLIC_KEYWORD) {
                return child;
            }
        }
        return null;
    }
}
