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
    
    private static final String REQUIRED_ARGS_CONSTRUCTOR = "lombok.RequiredArgsConstructor";
    
    public static void injectConstructor(Project project, Editor editor, PsiClass psiClass, BeanInfo beanInfo) {
        WriteCommandAction.runWriteCommandAction(project, () -> {
            try {
                if (fieldExists(psiClass, beanInfo)) {
                    return;
                }
                
                String fieldName = beanInfo.getFieldName();
                String typeName = beanInfo.getSimpleName();
                String fieldText = "private final " + typeName + " " + fieldName + ";";
                
                PsiElementFactory factory = JavaPsiFacade.getElementFactory(psiClass.getProject());
                PsiField field = factory.createFieldFromText(fieldText, psiClass);
                
                PsiField firstField = getFirstField(psiClass);
                if (firstField != null) {
                    psiClass.addBefore(field, firstField);
                } else {
                    psiClass.add(field);
                }
                
                addRequiredArgsConstructorAnnotation(psiClass, project);
                addImportIfNecessary(psiClass, beanInfo.getQualifiedName(), project);
                addImportIfNecessary(psiClass, REQUIRED_ARGS_CONSTRUCTOR, project);
                CodeStyleManager.getInstance(project).reformat(psiClass);
                
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
    }
    
    private static boolean fieldExists(PsiClass psiClass, BeanInfo beanInfo) {
        return psiClass.findFieldByName(beanInfo.getFieldName(), false) != null;
    }
    
    private static PsiField getFirstField(PsiClass psiClass) {
        PsiField[] fields = psiClass.getFields();
        return fields.length > 0 ? fields[0] : null;
    }
    
    private static void addRequiredArgsConstructorAnnotation(PsiClass psiClass, Project project) {
        PsiModifierList modifierList = psiClass.getModifierList();
        if (modifierList == null) {
            return;
        }
        
        if (modifierList.findAnnotation(REQUIRED_ARGS_CONSTRUCTOR) != null) {
            return;
        }
        
        PsiElementFactory factory = JavaPsiFacade.getElementFactory(project);
        try {
            PsiAnnotation annotation = factory.createAnnotationFromText("@lombok.RequiredArgsConstructor", psiClass);
            PsiElement firstElement = modifierList.getFirstChild();
            
            if (firstElement != null) {
                modifierList.addBefore(annotation, firstElement);
            } else {
                modifierList.add(annotation);
            }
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
