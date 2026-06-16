package com.xiaolin.beanInjector.util;

import com.intellij.openapi.editor.Document;
import com.intellij.openapi.project.Project;
import com.intellij.psi.JavaPsiFacade;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiElementFactory;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiImportList;
import com.intellij.psi.PsiJavaFile;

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
     * 生成一个不和现有字段冲突的字段名
     * 例如 com.a.UserService 和 com.b.UserService 会分别生成 userService 和 bUserService
     *
     * @param psiClass 目标类
     * @param baseName 基础字段名（由 BeanInfo.getFieldName() 生成）
     * @param qualifiedName Bean 的全限定名
     * @return 保证不重名的字段名
     */
    public static String resolveUniqueFieldName(PsiClass psiClass, String baseName, String qualifiedName) {
        if (!fieldExists(psiClass, baseName)) {
            return baseName;
        }
        // 从包名中提取不重复的前缀
        int lastDot = qualifiedName.lastIndexOf('.');
        if (lastDot < 0) {
            return baseName + "2";
        }
        String packageName = qualifiedName.substring(0, lastDot);
        String[] parts = packageName.split("\\.");
        // 从包名的最后一段开始往前尝试，生成有意义的前缀
        for (int i = parts.length - 1; i >= 0; i--) {
            String candidate = parts[i] + Character.toUpperCase(baseName.charAt(0)) + baseName.substring(1);
            if (!fieldExists(psiClass, candidate)) {
                return candidate;
            }
        }
        // 兜底：加数字后缀
        for (int suffix = 2; ; suffix++) {
            String candidate = baseName + suffix;
            if (!fieldExists(psiClass, candidate)) {
                return candidate;
            }
        }
    }

    /**
     * 根据光标行计算在类中的插入偏移量
     *
     * @param document 文档对象
     * @param caretLine 光标所在行
     * @param classStartOffset 类起始偏移
     * @param classEndOffset 类结束偏移
     * @return 插入文本的偏移量
     */
    public static int calculateInsertOffset(Document document, int caretLine,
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
