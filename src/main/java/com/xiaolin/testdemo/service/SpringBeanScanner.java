package com.xiaolin.testdemo.service;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.*;
import com.intellij.psi.search.FilenameIndex;
import com.intellij.psi.search.GlobalSearchScope;
import com.intellij.util.containers.ContainerUtil;
import com.xiaolin.testdemo.model.BeanInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Spring Bean 扫描服务
 * 用于扫描项目中所有的 Spring Bean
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
        // 每次调用都重新扫描，确保实时更新
        return performScan(project);
    }
    
    private static List<BeanInfo> performScan(Project project) {
        List<BeanInfo> result = new ArrayList<>();
        
        // 遍历所有 Spring 注解
        for (String annotation : SPRING_ANNOTATIONS) {
            try {
                // 查找注解类
                PsiClass annotationClass = JavaPsiFacade.getInstance(project)
                    .findClass(annotation, GlobalSearchScope.allScope(project));
                
                if (annotationClass == null) {
                    System.out.println("找不到注解类：" + annotation);
                    continue;
                }
                
                // 搜索所有使用该注解的类
                searchAnnotatedClasses(annotationClass, project, result);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
        
        System.out.println("扫描到的 Bean 数量：" + result.size());
        
        // 排序
        return result.stream()
            .sorted((a, b) -> a.getSimpleName().compareTo(b.getSimpleName()))
            .collect(Collectors.toList());
    }
    
    private static void searchAnnotatedClasses(PsiClass annotationClass, Project project, List<BeanInfo> result) {
        // 使用更大的搜索范围：整个项目和依赖项
        GlobalSearchScope scope = GlobalSearchScope.allScope(project);
        
        try {
            // 方法 1：使用 ReferencesSearch（精确查找）
            com.intellij.psi.search.searches.ReferencesSearch.search(annotationClass, scope).forEach(psiReference -> {
                try {
                    PsiElement element = psiReference.getElement();
                    
                    // 向上查找包含的类
                    PsiClass clazz = findContainingClass(element);
                    
                    if (clazz != null && isValidBean(clazz)) {
                        addBeanIfNotExists(clazz, result);
                    }
                } catch (Exception e) {
                    // 忽略错误
                }
            });
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    
    private static PsiClass findContainingClass(PsiElement element) {
        // 直接获取包含的类
        if (element instanceof PsiClass) {
            return (PsiClass) element;
        }
        
        // 向上查找父类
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
        // 允许接口存在（例如 MyBatis Mapper 接口）
        
        // 跳过抽象类（但允许接口）
        if (!clazz.isInterface() && clazz.hasModifierProperty("abstract")) {
            return false;
        }
        
        // 跳过匿名类
        if (clazz instanceof PsiAnonymousClass) {
            return false;
        }
        
        // 检查全限定名
        String qualifiedName = clazz.getQualifiedName();
        if (qualifiedName == null) {
            return false;
        }
        
        // 跳过 JDK 和 Spring 内部的类
        if (qualifiedName.startsWith("java.") || 
            qualifiedName.startsWith("javax.") || 
            qualifiedName.startsWith("org.springframework.")) {
            return false;
        }
        
        return true;
    }
    
    private static void addBeanIfNotExists(PsiClass clazz, List<BeanInfo> result) {
        String qualifiedName = clazz.getQualifiedName();
        
        // 检查是否已存在
        for (BeanInfo beanInfo : result) {
            if (beanInfo.getQualifiedName().equals(qualifiedName)) {
                return;
            }
        }
        
        // 添加 Bean
        String beanType = determineBeanType(clazz);
        result.add(new BeanInfo(
            clazz.getName(),
            qualifiedName,
            clazz,
            beanType
        ));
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
