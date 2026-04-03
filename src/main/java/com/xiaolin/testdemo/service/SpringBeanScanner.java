package com.xiaolin.testdemo.service;

import com.intellij.openapi.project.Project;
import com.intellij.psi.*;
import com.intellij.psi.search.GlobalSearchScope;
import com.intellij.util.containers.ContainerUtil;
import com.xiaolin.testdemo.model.BeanInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Spring Bean 扫描服务（修复版）
 */
public class SpringBeanScanner {
    
    private static final List<String> SPRING_ANNOTATIONS = ContainerUtil.list(
        "org.springframework.stereotype.Component",
        "org.springframework.stereotype.Service",
        "org.springframework.stereotype.Controller",
        "org.springframework.stereotype.Repository",
        "org.springframework.web.bind.annotation.RestController",
        "org.springframework.context.annotation.Configuration"
    );
    
    public static List<BeanInfo> scanAllBeans(Project project) {
        return performScan(project);
    }
    
    /**
     * 优化的扫描方法
     */
    public static List<BeanInfo> scanAllBeansOptimized(Project project) {
        return performScan(project);
    }
    
    private static List<BeanInfo> performScan(Project project) {
        List<BeanInfo> result = new ArrayList<>();
        
        for (String annotation : SPRING_ANNOTATIONS) {
            try {
                PsiClass annotationClass = JavaPsiFacade.getInstance(project)
                    .findClass(annotation, GlobalSearchScope.allScope(project));
                
                if (annotationClass == null) {
                    System.out.println("Annotation class not found: " + annotation);
                    continue;
                }
                
                System.out.println("Scanning for @" + annotation.substring(annotation.lastIndexOf('.') + 1));
                searchAnnotatedClasses(annotationClass, project, result);
            } catch (Exception e) {
                System.err.println("Error scanning annotation " + annotation + ": " + e.getMessage());
                e.printStackTrace();
            }
        }
        
        System.out.println("Total beans found: " + result.size());
        
        return result.stream()
            .sorted((a, b) -> a.getSimpleName().compareTo(b.getSimpleName()))
            .collect(Collectors.toList());
    }
    
    private static void searchAnnotatedClasses(PsiClass annotationClass, Project project, List<BeanInfo> result) {
        GlobalSearchScope scope = GlobalSearchScope.allScope(project);
        
        com.intellij.psi.search.searches.ReferencesSearch.search(annotationClass, scope).forEach(psiReference -> {
            try {
                PsiElement element = psiReference.getElement();
                PsiClass clazz = findContainingClass(element);
                
                if (clazz != null && isValidBean(clazz)) {
                    addBeanIfNotExists(clazz, result);
                }
            } catch (Exception e) {
                // 忽略异常
            }
        });
    }
    
    private static PsiClass findContainingClass(PsiElement element) {
        if (element instanceof PsiClass) {
            return (PsiClass) element;
        }
        
        PsiElement parent = element.getParent();
        while (parent != null) {
            if (parent instanceof PsiClass) {
                return (PsiClass) parent;
            }
            parent = parent.getParent();
        }
        
        return null;
    }
    
    private static boolean isValidBean(PsiClass clazz) {
        // 允许接口（如 MyBatis Mapper），跳过抽象类和匿名类
        if (!clazz.isInterface() && clazz.hasModifierProperty("abstract")) {
            return false;
        }
        
        if (clazz instanceof PsiAnonymousClass) {
            return false;
        }
        
        String qualifiedName = clazz.getQualifiedName();
        if (qualifiedName == null) {
            return false;
        }
        
        // 跳过 JDK 和 Spring 内部类
        return !(qualifiedName.startsWith("java.") || 
                 qualifiedName.startsWith("javax.") || 
                 qualifiedName.startsWith("org.springframework."));
    }
    
    private static void addBeanIfNotExists(PsiClass clazz, List<BeanInfo> result) {
        String qualifiedName = clazz.getQualifiedName();
        
        System.out.println("Checking bean: " + qualifiedName);
        
        // 检查是否已存在
        for (BeanInfo beanInfo : result) {
            if (beanInfo.getQualifiedName().equals(qualifiedName)) {
                System.out.println("  -> Bean already exists, skipping");
                return;
            }
        }
        
        BeanInfo beanInfo = new BeanInfo(
            clazz.getName(),
            qualifiedName,
            clazz,
            determineBeanType(clazz)
        );
        result.add(beanInfo);
        System.out.println("  -> Added bean: " + qualifiedName);
    }
    
    private static String determineBeanType(PsiClass clazz) {
        for (PsiAnnotation annotation : clazz.getAnnotations()) {
            String qualifiedName = annotation.getQualifiedName();
            if (qualifiedName == null) {
                continue;
            }
            
            if (qualifiedName.contains("Controller") || qualifiedName.contains("RestController")) {
                return "Controller";
            } else if (qualifiedName.contains("Service")) {
                return "Service";
            } else if (qualifiedName.contains("Repository")) {
                return "Repository";
            } else if (qualifiedName.contains("Configuration")) {
                return "Configuration";
            }
        }
        return "Component";
    }
}
