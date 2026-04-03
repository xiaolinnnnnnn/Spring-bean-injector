package com.xiaolin.testdemo.injector;

import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.psi.*;
import com.intellij.psi.codeStyle.CodeStyleManager;
import com.xiaolin.testdemo.model.BeanInfo;

/**
 * 构造器注入器 - 使用 Lombok @RequiredArgsConstructor 注解进行构造器注入
 */
public class ConstructorInjector {
    
    private static final String REQUIRED_ARGS_CONSTRUCTOR = "RequiredArgsConstructor";
    
    public static void injectConstructor(Project project, Editor editor, PsiClass psiClass, BeanInfo beanInfo) {
        WriteCommandAction.runWriteCommandAction(project, () -> {
            try {
                if (fieldExists(psiClass, beanInfo)) {
                    return;
                }
                
                String fieldName = beanInfo.getFieldName();
                String typeName = beanInfo.getSimpleName();
                
                // 1. 先在光标位置插入字段（使用 Document API）
                insertFieldAtCaretPosition(project, editor, psiClass, typeName, fieldName);
                
                // 2. 然后添加 @RequiredArgsConstructor 注解（使用 Document API）
                addRequiredArgsConstructorAnnotation(psiClass, project);
                
                // 3. 添加必要的导入
                addImportIfNecessary(psiClass, beanInfo.getQualifiedName(), project);
                addImportIfNecessary(psiClass, REQUIRED_ARGS_CONSTRUCTOR, project);
                
                // 4. 最后统一格式化一次
                CodeStyleManager.getInstance(project).reformat(psiClass);
                
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
    }
    
    private static boolean fieldExists(PsiClass psiClass, BeanInfo beanInfo) {
        return psiClass.findFieldByName(beanInfo.getFieldName(), false) != null;
    }
    
    /**
     * 在光标位置插入字段（使用 Document API 精确定位）
     */
    private static void insertFieldAtCaretPosition(Project project, Editor editor, 
                                                    PsiClass psiClass, String typeName, String fieldName) {
        com.intellij.openapi.editor.Document document = editor.getDocument();
        
        // 获取光标所在行
        int caretLine = editor.getCaretModel().getLogicalPosition().line;
        
        // 获取类的起始和结束位置
        int classStartOffset = psiClass.getTextRange().getStartOffset();
        int classEndOffset = psiClass.getTextRange().getEndOffset();
        
        // 计算目标行的偏移量
        int insertOffset;
        
        if (caretLine >= document.getLineCount()) {
            // 如果目标行超出范围，插入到类末尾
            insertOffset = classEndOffset;
        } else {
            // 获取目标行的起始偏移量
            int lineStartOffset = document.getLineStartOffset(caretLine);
            
            // 确保插入位置在类内部
            if (lineStartOffset < classStartOffset) {
                insertOffset = classStartOffset;
            } else if (lineStartOffset > classEndOffset) {
                insertOffset = classEndOffset;
            } else {
                insertOffset = lineStartOffset;
            }
        }
        
        // 获取该行的缩进
        String indent = getLineIndent(document, insertOffset);
        
        // 构建要插入的字段文本（带缩进）
        StringBuilder fieldText = new StringBuilder();
        fieldText.append(indent).append("private final ").append(typeName).append(" ").append(fieldName).append(";\n");
        
        // 在 Document 中直接插入文本
        document.insertString(insertOffset, fieldText.toString());
    }
    
    /**
     * 获取指定位置的行缩进
     */
    private static String getLineIndent(com.intellij.openapi.editor.Document document, int offset) {
        if (offset >= document.getTextLength()) {
            return "    "; // 默认 4 个空格缩进
        }
        
        int lineStart = document.getLineStartOffset(document.getLineNumber(offset));
        int lineEnd = document.getLineEndOffset(document.getLineNumber(offset));
        
        // 读取该行的前导空白字符作为缩进
        StringBuilder indent = new StringBuilder();
        for (int i = lineStart; i < lineEnd && i < document.getTextLength(); i++) {
            char c = document.getCharsSequence().charAt(i);
            if (c == ' ' || c == '\t') {
                indent.append(c);
            } else {
                break;
            }
        }
        
        // 如果没有找到缩进，使用默认的 4 个空格
        return indent.length() > 0 ? indent.toString() : "    ";
    }
    
    private static void addRequiredArgsConstructorAnnotation(PsiClass psiClass, Project project) {
        // 检查是否已经存在 @RequiredArgsConstructor 注解
        PsiModifierList modifierList = psiClass.getModifierList();
        if (modifierList == null || modifierList.findAnnotation(REQUIRED_ARGS_CONSTRUCTOR) != null) {
            return;
        }
        
        // 获取类所在的文件
        PsiFile containingFile = psiClass.getContainingFile();
        if (!(containingFile instanceof PsiJavaFile)) {
            return;
        }
        
        // 获取 Document 对象
        PsiJavaFile javaFile = (PsiJavaFile) containingFile;
        com.intellij.openapi.editor.Document document = 
            com.intellij.psi.PsiDocumentManager.getInstance(project).getDocument(javaFile);
        
        if (document == null) {
            return;
        }
        
        try {
            // 获取 public 关键字的位置（修饰符列表的第一个元素）
            PsiElement publicKeyword = null;
            for (PsiElement child : modifierList.getChildren()) {
                if (child.getNode().getElementType() == JavaTokenType.PUBLIC_KEYWORD) {
                    publicKeyword = child;
                    break;
                }
            }
            
            int insertOffset;
            
            if (publicKeyword != null) {
                // 如果有 public 关键字，在它之前插入（即该行的开始位置）
                insertOffset = publicKeyword.getTextOffset();
            } else {
                // 如果没有 public 关键字，在类开始位置插入
                insertOffset = psiClass.getTextRange().getStartOffset();
            }
            
            // 构建要插入的注解文本（注意：不需要额外的换行和缩进）
            StringBuilder annotationText = new StringBuilder();
            annotationText.append("@RequiredArgsConstructor\n");
            
            // 在 Document 中直接插入注解
            document.insertString(insertOffset, annotationText.toString());
            
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void addImportIfNecessary(PsiClass psiClass, String qualifiedName, Project project) {
        PsiFile containingFile = psiClass.getContainingFile();
        if (!(containingFile instanceof PsiJavaFile)) {
            return;
        }
        
        PsiJavaFile javaFile = (PsiJavaFile) containingFile;
        boolean alreadyImported = false;
        
        for (PsiClass importedClass : javaFile.getSingleClassImports(true)) {
            if (importedClass != null && qualifiedName.equals(importedClass.getQualifiedName())) {
                alreadyImported = true;
                break;
            }
        }
        
        if (!alreadyImported) {
            PsiElementFactory factory = JavaPsiFacade.getElementFactory(project);
            PsiImportList importList = javaFile.getImportList();
            
            if (importList != null) {
                PsiClass classToImport = JavaPsiFacade.getInstance(project).findClass(qualifiedName, javaFile.getResolveScope());
                if (classToImport != null) {
                    importList.add(factory.createImportStatement(classToImport));
                }
            }
        }
    }
}
