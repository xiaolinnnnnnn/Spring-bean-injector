package com.xiaolin.beanInjector.util;

import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.psi.JavaPsiFacade;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiElementFactory;
import com.intellij.psi.PsiField;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiImportList;
import com.intellij.psi.PsiJavaFile;
import com.intellij.psi.PsiMethod;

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
     * 生成一个不和现有字段冲突的字段名。
     * 如果同名字段已存在且类型也相同 → 视为重复注入，返回 null 让调用方跳过。
     * 如果同名字段已存在但类型不同 → 加数字后缀区分（如 userService2, userService3）。
     *
     * @param psiClass      目标类
     * @param baseName      基础字段名（由 BeanInfo.getFieldName() 生成）
     * @param qualifiedName 注入类型的全限定名（用于类型比对）
     * @return 不冲突的字段名；如果同名同类型字段已存在则返回 null（重复注入）
     */
    public static String resolveUniqueFieldName(PsiClass psiClass, String baseName, String qualifiedName) {
        PsiField existing = psiClass.findFieldByName(baseName, false);
        if (existing == null) {
            return baseName;
        }

        // 同名字段已存在，检查类型是否一致
        String existingType = existing.getType().getCanonicalText();
        // 对比注入类型的简短名称（能覆盖大部分场景）
        String injectionSimpleName = qualifiedName.substring(qualifiedName.lastIndexOf('.') + 1);
        if (existingType.equals(injectionSimpleName) || existingType.equals(qualifiedName)) {
            return null; // 同名字段且同类型 → 重复注入
        }

        // 同名字段但不同类型 → 数字后缀区分
        for (int suffix = 2; ; suffix++) {
            String candidate = baseName + suffix;
            if (psiClass.findFieldByName(candidate, false) == null) {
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
        if (caretLine >= document.getLineCount()) return classEndOffset;
        int lineStartOffset = document.getLineStartOffset(caretLine);
        if (lineStartOffset < classStartOffset) return classStartOffset;
        if (lineStartOffset > classEndOffset) return classEndOffset;
        return lineStartOffset;
    }

    // ======================== 光标定位插入（FieldInjector / ConstructorInjector 共用） ========================

    public static void insertAtCursor(PsiClass psiClass, PsiElement newElement, Editor editor) {
        PsiElement anchor = findAnchorMember(psiClass, editor);
        if (anchor != null) {
            psiClass.addAfter(newElement, anchor);
        } else {
            PsiElement first = findFirstMember(psiClass);
            if (first != null) psiClass.addBefore(newElement, first);
            else psiClass.add(newElement);
        }
    }

    public static PsiElement findAnchorMember(PsiClass psiClass, Editor editor) {
        int offset = editor.getCaretModel().getOffset();
        PsiFile file = psiClass.getContainingFile();
        if (file == null) return null;
        PsiElement atCaret = file.findElementAt(offset);
        if (atCaret == null) return null;
        for (PsiElement el = atCaret; el != null && el != psiClass; el = el.getParent()) {
            if (el.getParent() == psiClass && isClassMember(el)) return findPrevMember(psiClass, el);
        }
        PsiElement prev = null;
        for (PsiElement child : psiClass.getChildren()) {
            if (!isClassMember(child)) continue;
            if (child.getTextRange().getStartOffset() < offset) prev = child;
            else break;
        }
        return prev;
    }

    public static boolean isClassMember(PsiElement el) {
        return el instanceof PsiField || el instanceof PsiMethod || el instanceof PsiClass;
    }

    public static PsiElement findPrevMember(PsiClass psiClass, PsiElement current) {
        PsiElement prev = null;
        for (PsiElement child : psiClass.getChildren()) {
            if (!isClassMember(child)) continue;
            if (child == current) return prev;
            prev = child;
        }
        return null;
    }

    public static PsiElement findFirstMember(PsiClass psiClass) {
        for (PsiElement child : psiClass.getChildren()) {
            if (isClassMember(child)) return child;
        }
        return null;
    }
}
