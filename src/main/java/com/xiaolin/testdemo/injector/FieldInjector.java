package com.xiaolin.testdemo.injector;

import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.psi.*;
import com.intellij.psi.codeStyle.CodeStyleManager;
import com.xiaolin.testdemo.model.BeanInfo;

/**
 * 字段注入器 - 使用 @Autowired 注解进行字段注入
 */
public class FieldInjector {
    
    private static final String AUTOWIRED_ANNOTATION = "org.springframework.beans.factory.annotation.Autowired";
    
    public static void injectField(Project project, Editor editor, PsiClass psiClass, BeanInfo beanInfo) {
        WriteCommandAction.runWriteCommandAction(project, () -> {
            try {
                if (fieldExists(psiClass, beanInfo)) {
                    return;
                }
                
                String fieldName = beanInfo.getFieldName();
                String typeName = beanInfo.getSimpleName();
                String fieldText = "@Autowired\nprivate " + typeName + " " + fieldName + ";";
                
                PsiElementFactory factory = JavaPsiFacade.getElementFactory(psiClass.getProject());
                PsiField field = factory.createFieldFromText(fieldText, psiClass);
                
                PsiField firstField = getFirstField(psiClass);
                if (firstField != null) {
                    psiClass.addBefore(field, firstField);
                } else {
                    psiClass.add(field);
                }
                
                addImportIfNecessary(psiClass, beanInfo.getQualifiedName(), project);
                addImportIfNecessary(psiClass, AUTOWIRED_ANNOTATION, project);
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
