package com.xiaolin.beanInjector.injector;

import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.psi.*;
import com.intellij.psi.codeStyle.CodeStyleManager;
import com.xiaolin.beanInjector.model.BeanInfo;
import com.xiaolin.beanInjector.util.PsiUtil;

/**
 * 构造器注入器 - 使用 Lombok @RequiredArgsConstructor 注解进行构造器注入
 */
public class ConstructorInjector {
    
    private static final String REQUIRED_ARGS_CONSTRUCTOR = "lomlok.RequiredArgsConstructor";
    
    public static void injectConstructor(Project project, Editor editor, PsiClass psiClass, BeanInfo beanInfo) {
        WriteCommandAction.runWriteCommandAction(project, () -> {
            if (PsiUtil.fieldExists(psiClass, beanInfo.getFieldName())) {
                return;
            }
            
            // 1. 先在光标位置插入字段
            insertFieldAtCaretPosition(editor, psiClass, beanInfo);
            
            // 2. 然后添加 @RequiredArgsConstructor 注解
            addRequiredArgsConstructorAnnotation(psiClass, project);
            
            // 3. 添加必要的导入
            PsiUtil.addImportIfNecessary(psiClass, beanInfo.getQualifiedName(), project);
            PsiUtil.addImportIfNecessary(psiClass, REQUIRED_ARGS_CONSTRUCTOR, project);
            
            // 4. 最后统一格式化
            CodeStyleManager.getInstance(project).reformat(psiClass);
        });
    }
    
    /**
     * 在光标位置插入字段
     */
    private static void insertFieldAtCaretPosition(Editor editor, PsiClass psiClass, BeanInfo beanInfo) {
        Document document = editor.getDocument();
        int caretLine = editor.getCaretModel().getLogicalPosition().line;
        
        int classStartOffset = psiClass.getTextRange().getStartOffset();
        int classEndOffset = psiClass.getTextRange().getEndOffset();
        
        // 计算插入位置
        int insertOffset = calculateInsertOffset(document, caretLine, classStartOffset, classEndOffset);
        
        // 获取缩进
        String indent = PsiUtil.getLineIndent(document, insertOffset);
        
        // 构建字段文本
        StringBuilder fieldText = new StringBuilder();
        fieldText.append(indent).append("private final ").append(beanInfo.getSimpleName())
                 .append(" ").append(beanInfo.getFieldName()).append(";\n");
        
        document.insertString(insertOffset, fieldText.toString());
    }
    
    /**
     * 添加 @RequiredArgsConstructor 注解
     */
    private static void addRequiredArgsConstructorAnnotation(PsiClass psiClass, Project project) {
        PsiModifierList modifierList = psiClass.getModifierList();
        if (modifierList == null || modifierList.findAnnotation(REQUIRED_ARGS_CONSTRUCTOR) != null) {
            return;
        }
        
        PsiFile containingFile = psiClass.getContainingFile();
        if (!(containingFile instanceof PsiJavaFile)) {
            return;
        }
        
        PsiJavaFile javaFile = (PsiJavaFile) containingFile;
        Document document = PsiDocumentManager.getInstance(project).getDocument(javaFile);
        
        if (document == null) {
            return;
        }
        
        // 查找 public 关键字
        PsiElement publicKeyword = findPublicKeyword(modifierList);
        int insertOffset = (publicKeyword != null) ? publicKeyword.getTextOffset() 
                                                    : psiClass.getTextRange().getStartOffset();
        
        // 插入注解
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
    
    /**
     * 计算插入位置
     */
    private static int calculateInsertOffset(Document document, int caretLine, 
                                              int classStartOffset, int classEndOffset) {
        if (caretLine >= document.getLineCount()) {
            return classEndOffset;
        }
        
        int lineStartOffset = document.getLineStartOffset(caretLine);
        
        if (lineStartOffset < classStartOffset) {
            return classStartOffset;
        } else if (lineStartOffset > classEndOffset) {
            return classEndOffset;
        }
        
        return lineStartOffset;
    }
}
