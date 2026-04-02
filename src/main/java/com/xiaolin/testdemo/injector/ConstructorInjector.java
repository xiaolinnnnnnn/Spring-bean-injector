package com.xiaolin.testdemo.injector;

import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.psi.*;
import com.intellij.psi.codeStyle.CodeStyleManager;
import com.xiaolin.testdemo.model.BeanInfo;

/**
 * 构造器注入器
 * 通过 Lombok @RequiredArgsConstructor 注解进行构造器注入
 * 
 * 注入规则：
 * 1. 使用 private final 修饰字段
 * 2. 添加或更新 @RequiredArgsConstructor 注解
 * 3. Lombok 会自动生成构造器
 * 4. 自动添加必要的 import 语句
 */
public class ConstructorInjector {
    
    /**
     * Lombok RequiredArgsConstructor 注解的全限定名
     */
    private static final String REQUIRED_ARGS_CONSTRUCTOR = "lombok.RequiredArgsConstructor";
    
    /**
     * 执行构造器注入
     * 
     * @param project IDEA 项目对象
     * @param editor 当前编辑器
     * @param psiClass 目标类（要注入 Bean 的类）
     * @param beanInfo 要注入的 Bean 信息
     */
    public static void injectConstructor(Project project, Editor editor, PsiClass psiClass, BeanInfo beanInfo) {
        // 在写入命令中执行，确保 PSI 修改的线程安全
        WriteCommandAction.runWriteCommandAction(project, () -> {
            try {
                // 检查是否已经存在该字段
                if (fieldExists(psiClass, beanInfo)) {
                    return; // 已存在则不重复注入
                }
                
                // 创建字段声明（private final）
                PsiField field = createFinalField(psiClass, beanInfo);
                
                // 将字段添加到类中（添加到第一个字段之前，保持代码整洁）
                PsiField firstField = getFirstField(psiClass);
                if (firstField != null) {
                    psiClass.addBefore(field, firstField);
                } else {
                    psiClass.add(field);
                }
                
                // 添加或更新 @RequiredArgsConstructor 注解
                addOrUpdateNoArgsConstructorAnnotation(psiClass, project);
                
                // 添加 import 语句
                addImportIfNecessary(psiClass, beanInfo.getQualifiedName(), project);
                addImportIfNecessary(psiClass, REQUIRED_ARGS_CONSTRUCTOR, project);
                
                // 格式化代码
                CodeStyleManager.getInstance(project).reformat(psiClass);
                
            } catch (Exception e) {
                e.printStackTrace();
                // 可以在这里添加错误提示
            }
        });
    }
    
    /**
     * 检查字段是否已存在
     * 
     * @param psiClass 目标类
     * @param beanInfo Bean 信息
     * @return 字段是否存在
     */
    private static boolean fieldExists(PsiClass psiClass, BeanInfo beanInfo) {
        String fieldName = beanInfo.getFieldName();
        PsiField existingField = psiClass.findFieldByName(fieldName, false);
        return existingField != null;
    }
    
    /**
     * 获取类中的第一个字段
     * 用于确定插入位置
     * 
     * @param psiClass 目标类
     * @return 第一个字段，如果没有则返回 null
     */
    private static PsiField getFirstField(PsiClass psiClass) {
        PsiField[] fields = psiClass.getFields();
        return fields.length > 0 ? fields[0] : null;
    }
    
    /**
     * 创建 final 字段声明
     * 
     * @param psiClass 目标类
     * @param beanInfo Bean 信息
     * @return 创建的 PsiField 对象
     */
    private static PsiField createFinalField(PsiClass psiClass, BeanInfo beanInfo) {
        PsiElementFactory factory = JavaPsiFacade.getElementFactory(psiClass.getProject());
        String fieldName = beanInfo.getFieldName();
        String typeName = beanInfo.getSimpleName();
        
        // 创建字段：private final String fieldName;
        return factory.createFieldFromText(
            String.format("private final %s %s;", typeName, fieldName),
            psiClass
        );
    }
    
    /**
     * 添加或更新 @RequiredArgsConstructor 注解
     * 如果已存在则不重复添加
     * 
     * @param psiClass 目标类
     * @param project IDEA 项目对象
     */
    private static void addOrUpdateNoArgsConstructorAnnotation(PsiClass psiClass, Project project) {
        PsiModifierList modifierList = psiClass.getModifierList();
        
        if (modifierList == null) {
            return;
        }
        
        // 检查是否已有 @RequiredArgsConstructor 注解
        PsiAnnotation existingAnnotation = modifierList.findAnnotation(REQUIRED_ARGS_CONSTRUCTOR);
        
        if (existingAnnotation == null) {
            // 不存在则添加
            PsiElementFactory factory = JavaPsiFacade.getElementFactory(project);
            PsiAnnotation annotation = factory.createAnnotationFromText(
                "@" + REQUIRED_ARGS_CONSTRUCTOR.substring(REQUIRED_ARGS_CONSTRUCTOR.lastIndexOf('.') + 1), 
                psiClass
            );
            modifierList.add(annotation);
        }
        // 如果已存在，不做任何操作
    }
    
    /**
     * 添加 import 语句（如果尚未导入）
     * 
     * @param psiClass 目标类
     * @param qualifiedName 全限定名
     * @param project IDEA 项目对象
     */
    private static void addImportIfNecessary(PsiClass psiClass, String qualifiedName, Project project) {
        // 检查是否已经导入
        PsiFile containingFile = psiClass.getContainingFile();
        if (containingFile instanceof PsiJavaFile) {
            PsiJavaFile javaFile = (PsiJavaFile) containingFile;
            
            // 检查是否已导入
            boolean alreadyImported = false;
            PsiClass[] importClasses = javaFile.getSingleClassImports(true);
            for (PsiClass importedClass : importClasses) {
                if (importedClass != null && qualifiedName.equals(importedClass.getQualifiedName())) {
                    alreadyImported = true;
                    break;
                }
            }
            
            // 如果未导入，则添加 import 语句
            if (!alreadyImported) {
                PsiElementFactory factory = JavaPsiFacade.getElementFactory(project);
                PsiImportList importList = javaFile.getImportList();
                
                if (importList != null) {
                    // 创建一个新的 import 语句
                    PsiClass classToImport = JavaPsiFacade.getInstance(project).findClass(qualifiedName, javaFile.getResolveScope());
                    if (classToImport != null) {
                        importList.add(factory.createImportStatement(classToImport));
                    }
                }
            }
        }
    }
}
