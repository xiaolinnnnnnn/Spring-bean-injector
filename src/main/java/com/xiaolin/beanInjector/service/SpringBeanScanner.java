package com.xiaolin.beanInjector.service;

import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.project.Project;
import com.intellij.psi.*;
import com.intellij.psi.search.GlobalSearchScope;
import com.intellij.psi.search.searches.ReferencesSearch;
import com.intellij.util.containers.ContainerUtil;
import com.xiaolin.beanInjector.model.BeanInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Spring Bean 扫描服务
 * 支持：@Component, @Service, @Controller, @RestController, @Repository, @Configuration, @Mapper
 */
public class SpringBeanScanner {

    private static final Logger LOG = Logger.getInstance(SpringBeanScanner.class);
    
    private static final List<String> SPRING_ANNOTATIONS = ContainerUtil.list(
        "org.springframework.stereotype.Component",
        "org.springframework.stereotype.Service",
        "org.springframework.stereotype.Controller",
        "org.springframework.stereotype.Repository",
        "org.springframework.web.bind.annotation.RestController",
        "org.springframework.context.annotation.Configuration"
    );
    
    /**
     * 扫描项目中所有的 Spring Bean
     * 
     * @param project 项目对象
     * @return Bean 信息列表
     */
    public static List<BeanInfo> scanAllBeans(Project project) {
        List<BeanInfo> result = new ArrayList<>();
        
        // 1. 扫描 Spring 原生注解
        for (String annotation : SPRING_ANNOTATIONS) {
            try {
                PsiClass annotationClass = JavaPsiFacade.getInstance(project)
                    .findClass(annotation, GlobalSearchScope.allScope(project));
                
                if (annotationClass == null) {
                    continue;
                }
                
                searchAnnotatedClasses(annotationClass, project, result);
            } catch (Exception e) {
                LOG.warn("Failed to search annotated classes for: " + annotation, e);
            }
        }
        
        // 2. 扫描 MyBatis @Mapper 注解
        try {
            PsiClass mapperAnnotationClass = JavaPsiFacade.getInstance(project)
                .findClass("org.apache.ibatis.annotations.Mapper", GlobalSearchScope.allScope(project));
            
            if (mapperAnnotationClass != null) {
                scanMapperClasses(mapperAnnotationClass, project, result);
            }
        } catch (Exception e) {
            LOG.warn("Failed to scan MyBatis @Mapper classes", e);
        }

        // 3. 按名称排序并检测同名冲突，设置 @Qualifier
        result.sort((a, b) -> a.getSimpleName().compareTo(b.getSimpleName()));
        detectAndMarkQualifierConflicts(result);

        return result;
    }
    
    /**
     * 搜索标注了特定注解的类
     */
    private static void searchAnnotatedClasses(PsiClass annotationClass, Project project, List<BeanInfo> result) {
        GlobalSearchScope scope = GlobalSearchScope.allScope(project);
        
        ReferencesSearch.search(annotationClass, scope).forEach(psiReference -> {
            try {
                PsiElement element = psiReference.getElement();
                PsiClass clazz = findContainingClass(element);
                
                if (clazz != null && isValidBean(clazz)) {
                    addBeanIfNotExists(clazz, result);
                }
            } catch (Exception e) {
                LOG.warn("Error processing PSI reference in bean scan", e);
            }
        });
    }
    
    /**
     * 查找包含的类
     */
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
    
    /**
     * 验证是否是有效的 Bean
     */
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
    
    /**
     * 添加 Bean（如果不存在）
     */
    private static void addBeanIfNotExists(PsiClass clazz, List<BeanInfo> result) {
        String qualifiedName = clazz.getQualifiedName();
        
        // 检查是否已存在
        for (BeanInfo beanInfo : result) {
            if (beanInfo.getQualifiedName().equals(qualifiedName)) {
                return;
            }
        }
        
        result.add(new BeanInfo(
            clazz.getName(),
            qualifiedName,
            clazz,
            determineBeanType(clazz)
        ));
    }
    
    /**
     * 确定 Bean 类型
     */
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
    
    /**
     * 扫描 MyBatis Mapper 接口
     */
    private static void scanMapperClasses(PsiClass mapperAnnotation, Project project, List<BeanInfo> result) {
        GlobalSearchScope scope = GlobalSearchScope.allScope(project);
        
        ReferencesSearch.search(mapperAnnotation, scope).forEach(psiReference -> {
            try {
                PsiElement element = psiReference.getElement();
                PsiClass clazz = findContainingClass(element);
                
                if (clazz != null && clazz.isInterface()) {
                    String qualifiedName = clazz.getQualifiedName();
                    if (qualifiedName != null && !qualifiedName.startsWith("java.")) {
                        // 检查是否已存在
                        boolean exists = false;
                        for (BeanInfo beanInfo : result) {
                            if (beanInfo.getQualifiedName().equals(qualifiedName)) {
                                exists = true;
                                break;
                            }
                        }
                        
                        if (!exists) {
                            result.add(new BeanInfo(
                                clazz.getName(),
                                qualifiedName,
                                clazz,
                                "Mapper"
                            ));
                        }
                    }
                }
            } catch (Exception e) {
                LOG.warn("Error processing PSI reference in bean scan", e);
            }
        });
    }

    /**
     * 检测同简单名冲突的 Bean，并为其设置 @Qualifier 值
     */
    private static void detectAndMarkQualifierConflicts(List<BeanInfo> beans) {
        // 统计每个简单名称出现的次数
        java.util.Map<String, java.util.List<BeanInfo>> nameGroups = new java.util.HashMap<>();
        for (BeanInfo bean : beans) {
            nameGroups.computeIfAbsent(bean.getSimpleName(), k -> new ArrayList<>()).add(bean);
        }

        // 对出现多次的名称，为每个 Bean 生成唯一 qualifier
        for (java.util.List<BeanInfo> group : nameGroups.values()) {
            if (group.size() <= 1) {
                continue;
            }
            for (BeanInfo bean : group) {
                bean.setRequiresQualifier(true);
                bean.setQualifierValue(bean.getQualifiedName());
            }
        }
    }
}
