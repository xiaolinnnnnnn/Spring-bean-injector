package com.xiaolin.beanInjector.util;

import com.intellij.openapi.editor.Document;
import com.intellij.openapi.project.Project;
import com.intellij.psi.*;

/**
 * PSI 工具类
 * 提供常用的 PSI 操作方法
 */
public class PsiUtil {
    
    /**
     * 获取指定位置的行缩进
     * 
     * @param document 文档对象
     * @param offset 偏移量
     * @return 缩进字符串
     */
    public static String getLineIndent(Document document, int offset) {
        if (offset >= document.getTextLength()) {
            return "    "; // 默认 4 个空格缩进
        }
        
        int lineStart = document.getLineStartOffset(document.getLineNumber(offset));
        int lineEnd = document.getLineEndOffset(document.getLineNumber(offset));
        
        StringBuilder indent = new StringBuilder();
        for (int i = lineStart; i < lineEnd && i < document.getTextLength(); i++) {
            char c = document.getCharsSequence().charAt(i);
            if (c == ' ' || c == '\t') {
                indent.append(c);
            } else {
                break;
            }
        }
        
        return indent.length() > 0 ? indent.toString() : "    ";
    }
    
    /**
     * 添加导入语句（如果不存在）
     * 
     * @param psiClass 目标类
     * @param qualifiedName 全限定名
     * @param project 项目对象
     */
    public static void addImportIfNecessary(PsiClass psiClass, String qualifiedName, Project project) {
        PsiFile containingFile = psiClass.getContainingFile();
        if (!(containingFile instanceof PsiJavaFile)) {
            return;
        }
        
        PsiJavaFile javaFile = (PsiJavaFile) containingFile;
        PsiImportList importList = javaFile.getImportList();
        
        if (importList == null) {
            return;
        }
        
        // 检查是否已导入
        for (PsiClass importedClass : javaFile.getSingleClassImports(true)) {
            if (importedClass != null && qualifiedName.equals(importedClass.getQualifiedName())) {
                return;
            }
        }
        
        // 添加导入
        PsiElementFactory factory = JavaPsiFacade.getElementFactory(project);
        PsiClass classToImport = JavaPsiFacade.getInstance(project)
            .findClass(qualifiedName, javaFile.getResolveScope());
        
        if (classToImport != null) {
            importList.add(factory.createImportStatement(classToImport));
        }
    }
    
    /**
     * 检查字段是否存在
     * 
     * @param psiClass 目标类
     * @param fieldName 字段名
     * @return 字段是否存在
     */
    public static boolean fieldExists(PsiClass psiClass, String fieldName) {
        return psiClass.findFieldByName(fieldName, false) != null;
    }
    
    /**
     * 从 PsiType 中解析 PsiClass
     * 
     * @param type PSI 类型
     * @return 解析出的 PsiClass，如果无法解析则返回 null
     */
    public static PsiClass resolveClassInType(PsiType type) {
        if (type == null) {
            return null;
        }
        
        // 如果是 PsiClassType，直接解析
        if (type instanceof PsiClassType) {
            PsiClassType classType = (PsiClassType) type;
            return classType.resolve();
        }
        
        return null;
    }
}
