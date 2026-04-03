package com.xiaolin.beanInjector.injector;

import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.psi.PsiClass;
import com.intellij.psi.codeStyle.CodeStyleManager;
import com.xiaolin.beanInjector.model.BeanInfo;
import com.xiaolin.beanInjector.util.PsiUtil;

/**
 * 字段注入器 - 使用 @Autowired 注解进行字段注入
 */
public class FieldInjector {
    
    private static final String AUTOWIRED_ANNOTATION = "org.springframework.beans.factory.annotation.Autowired";
    
    public static void injectField(Project project, Editor editor, PsiClass psiClass, BeanInfo beanInfo) {
        WriteCommandAction.runWriteCommandAction(project, () -> {
            if (PsiUtil.fieldExists(psiClass, beanInfo.getFieldName())) {
                return;
            }
            
            // 1. 在光标位置插入字段
            insertFieldAtCaretPosition(editor, psiClass, beanInfo);
            
            // 2. 格式化代码
            CodeStyleManager.getInstance(project).reformat(psiClass);
            
            // 3. 添加导入
            PsiUtil.addImportIfNecessary(psiClass, beanInfo.getQualifiedName(), project);
            PsiUtil.addImportIfNecessary(psiClass, AUTOWIRED_ANNOTATION, project);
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
        fieldText.append(indent).append("@Autowired\n");
        fieldText.append(indent).append("private ").append(beanInfo.getSimpleName())
                 .append(" ").append(beanInfo.getFieldName()).append(";\n");
        
        document.insertString(insertOffset, fieldText.toString());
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
