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
 * 构造器注入器 - 支持 Lombok @RequiredArgsConstructor 和显式构造函数两种方式
 *
 * <p>Lombok 方式：生成 private final 字段 + 类级 @RequiredArgsConstructor</p>
 * <p>显式方式：生成 private final 字段 + 显式 public 构造函数，Spring 4.3+ 单构造函数自动识别无需 @Autowired</p>
 */
public class ConstructorInjector {

    private static final String REQUIRED_ARGS_CONSTRUCTOR = "lombok.RequiredArgsConstructor";
    private static final String QUALIFIER_ANNOTATION = "org.springframework.beans.factory.annotation.Qualifier";

    /** Lombok @RequiredArgsConstructor 方式 */
    public static void injectLombok(Project project, Editor editor, PsiClass psiClass, BeanInfo beanInfo) {
        WriteCommandAction.runWriteCommandAction(project, () -> {
            String fieldName = PsiUtil.resolveUniqueFieldName(psiClass, beanInfo.getFieldName(), beanInfo.getInjectionTypeQualifiedName());
            if (fieldName == null) return;

            Document document = editor.getDocument();
            insertFinalField(editor, psiClass, beanInfo, fieldName);
            addRequiredArgsConstructorAnnotation(psiClass, document);
            PsiDocumentManager.getInstance(project).commitDocument(document);

            PsiUtil.addImportIfNecessary(psiClass, beanInfo.getInjectionTypeQualifiedName(), project);
            PsiUtil.addImportIfNecessary(psiClass, REQUIRED_ARGS_CONSTRUCTOR, project);
            if (beanInfo.requiresQualifier()) {
                PsiUtil.addImportIfNecessary(psiClass, QUALIFIER_ANNOTATION, project);
            }
            CodeStyleManager.getInstance(project).reformat(psiClass);
        });
    }

    /** 显式构造函数注入（Spring 4.3+ 单构造函数无需 @Autowired） */
    public static void injectExplicitConstructor(Project project, Editor editor, PsiClass psiClass, BeanInfo beanInfo) {
        WriteCommandAction.runWriteCommandAction(project, () -> {
            String fieldName = PsiUtil.resolveUniqueFieldName(psiClass, beanInfo.getFieldName(), beanInfo.getInjectionTypeQualifiedName());
            if (fieldName == null) return;

            Document document = editor.getDocument();
            insertFinalField(editor, psiClass, beanInfo, fieldName);
            insertExplicitConstructor(psiClass, beanInfo, fieldName, document);
            PsiDocumentManager.getInstance(project).commitDocument(document);

            PsiUtil.addImportIfNecessary(psiClass, beanInfo.getInjectionTypeQualifiedName(), project);
            CodeStyleManager.getInstance(project).reformat(psiClass);
        });
    }

    private static void insertFinalField(Editor editor, PsiClass psiClass, BeanInfo beanInfo, String fieldName) {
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

    private static void insertExplicitConstructor(PsiClass psiClass, BeanInfo beanInfo, String fieldName, Document document) {
        int classEndOffset = psiClass.getTextRange().getEndOffset();
        String indent = PsiUtil.getLineIndent(document, psiClass.getTextRange().getStartOffset());
        String className = psiClass.getName();

        StringBuilder ctorText = new StringBuilder();
        ctorText.append("\n");
        ctorText.append(indent).append("public ").append(className).append("(")
                .append(beanInfo.getInjectionTypeSimpleName()).append(" ").append(fieldName).append(") {\n");
        ctorText.append(indent).append("    this.").append(fieldName).append(" = ").append(fieldName).append(";\n");
        ctorText.append(indent).append("}\n");

        document.insertString(classEndOffset, ctorText.toString());
    }

    private static void addRequiredArgsConstructorAnnotation(PsiClass psiClass, Document document) {
        PsiModifierList modifierList = psiClass.getModifierList();
        if (modifierList == null || modifierList.findAnnotation(REQUIRED_ARGS_CONSTRUCTOR) != null) return;

        PsiElement publicKeyword = findPublicKeyword(modifierList);
        int insertOffset = (publicKeyword != null) ? publicKeyword.getTextOffset() : psiClass.getTextRange().getStartOffset();
        document.insertString(insertOffset, "@RequiredArgsConstructor\n");
    }

    private static PsiElement findPublicKeyword(PsiModifierList modifierList) {
        for (PsiElement child : modifierList.getChildren()) {
            if (child.getNode().getElementType() == JavaTokenType.PUBLIC_KEYWORD) return child;
        }
        return null;
    }
}
