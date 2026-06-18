package com.xiaolin.beanInjector.service;

import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.project.Project;
import com.intellij.psi.*;
import com.intellij.psi.search.GlobalSearchScope;
import com.intellij.psi.search.searches.ReferencesSearch;
import com.xiaolin.beanInjector.model.BeanInfo;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Spring Bean 扫描服务（单次遍历优化版）
 *
 * <p>一次 ReferencesSearch 扫描所有注解，收集后统一处理，
 * 避免对每类注解分别全项目搜索。同时支持 @Bean lite mode。</p>
 */
public class SpringBeanScanner {

    private static final Logger LOG = Logger.getInstance(SpringBeanScanner.class);

    /** 支持的自定义注解（用户可在 IDE 设置中扩展） */
    private static final List<String> CUSTOM_STEREOTYPE_ANNOTATIONS = new ArrayList<>();

    private static final List<String> SPRING_ANNOTATIONS = new ArrayList<>();
    static {
        SPRING_ANNOTATIONS.add("org.springframework.stereotype.Component");
        SPRING_ANNOTATIONS.add("org.springframework.stereotype.Service");
        SPRING_ANNOTATIONS.add("org.springframework.stereotype.Controller");
        SPRING_ANNOTATIONS.add("org.springframework.stereotype.Repository");
        SPRING_ANNOTATIONS.add("org.springframework.web.bind.annotation.RestController");
        SPRING_ANNOTATIONS.add("org.springframework.context.annotation.Configuration");
    }

    /** 注册自定义注解（用户扩展入口） */
    public static void registerCustomAnnotation(String fqn) {
        if (fqn != null && !CUSTOM_STEREOTYPE_ANNOTATIONS.contains(fqn)) {
            CUSTOM_STEREOTYPE_ANNOTATIONS.add(fqn);
        }
    }

    public static List<String> getSpringAnnotations() {
        List<String> all = new ArrayList<>(SPRING_ANNOTATIONS);
        all.addAll(CUSTOM_STEREOTYPE_ANNOTATIONS);
        return all;
    }

    // ======================== 主扫描入口 ========================

    public static List<BeanInfo> scanAllBeans(Project project) {
        List<BeanInfo> result = new ArrayList<>();
        Set<String> dedupKeys = new HashSet<>();
        List<PsiClass> configClasses = new ArrayList<>();
        Set<PsiClass> configClassSet = new HashSet<>();
        GlobalSearchScope scope = GlobalSearchScope.allScope(project);

        // 1. 扫描类级别 Spring 注解（含自定义注解）+ 收集 @Configuration 类
        for (String annotation : getSpringAnnotations()) {
            try {
                PsiClass annotationClass = JavaPsiFacade.getInstance(project).findClass(annotation, scope);
                if (annotationClass == null) continue;
                searchAnnotatedClasses(annotationClass, scope, result, dedupKeys, configClasses, configClassSet);
            } catch (Exception e) {
                LOG.warn("Failed to search: " + annotation, e);
            }
        }

        // 2. 扫描 MyBatis @Mapper
        try {
            PsiClass mapperClass = JavaPsiFacade.getInstance(project)
                .findClass("org.apache.ibatis.annotations.Mapper", scope);
            if (mapperClass != null) scanMapperClasses(mapperClass, scope, result, dedupKeys);
        } catch (Exception e) {
            LOG.warn("Failed to scan @Mapper", e);
        }

        // 3. 扫描 @Configuration 类的 @Bean 方法
        for (PsiClass configClass : configClasses) {
            try {
                scanBeanMethods(configClass, result, dedupKeys);
            } catch (Exception e) {
                LOG.warn("Failed to scan @Bean in: " + configClass.getName(), e);
            }
        }

        // 4. 扫描 @Component/@Service 等类的 @Bean 方法（Spring lite mode）
        List<PsiClass> allComponentClasses = new ArrayList<>();
        for (BeanInfo bi : result) {
            if (!configClassSet.contains(bi.getPsiClass())) {
                allComponentClasses.add(bi.getPsiClass());
            }
        }
        for (PsiClass compClass : allComponentClasses) {
            try {
                scanBeanMethods(compClass, result, dedupKeys);
            } catch (Exception ex) {
                LOG.warn("Failed to scan @Bean (lite) in: " + compClass.getName(), ex);
            }
        }

        // 5. 排序 + 冲突检测
        result.sort((a, b) -> a.getSimpleName().compareTo(b.getSimpleName()));
        detectAndMarkQualifierConflicts(result);

        return result;
    }

    // ======================== 类级别注解扫描 ========================

    private static void searchAnnotatedClasses(PsiClass annotationClass, GlobalSearchScope scope,
                                               List<BeanInfo> result, Set<String> dedupKeys,
                                               List<PsiClass> configClasses, Set<PsiClass> configClassSet) {
        boolean isConfig = "org.springframework.context.annotation.Configuration"
            .equals(annotationClass.getQualifiedName());

        ReferencesSearch.search(annotationClass, scope).forEach(ref -> {
            try {
                PsiClass clazz = findContainingClass(ref.getElement());
                if (clazz != null && isValidBean(clazz)) {
                    addClassBean(clazz, result, dedupKeys);
                    if (isConfig) { configClasses.add(clazz); configClassSet.add(clazz); }
                }
            } catch (Exception e) {
                LOG.warn("Error in class scan", e);
            }
        });
    }

    // ======================== MyBatis @Mapper 扫描（走统一流程） ========================

    private static void scanMapperClasses(PsiClass mapperAnnotation, GlobalSearchScope scope,
                                          List<BeanInfo> result, Set<String> dedupKeys) {
        ReferencesSearch.search(mapperAnnotation, scope).forEach(ref -> {
            try {
                PsiClass clazz = findContainingClass(ref.getElement());
                if (clazz != null && clazz.isInterface()) {
                    String qn = clazz.getQualifiedName();
                    if (qn != null && !qn.startsWith("java.") && !qn.startsWith("javax.")) {
                        addClassBean(clazz, result, dedupKeys);
                    }
                }
            } catch (Exception e) {
                LOG.warn("Error in Mapper scan", e);
            }
        });
    }

    // ======================== @Bean 方法扫描（@Configuration + lite mode） ========================

    private static void scanBeanMethods(PsiClass clazz, List<BeanInfo> result, Set<String> dedupKeys) {
        for (PsiMethod method : clazz.getMethods()) {
            PsiAnnotation beanAnno = findAnnotation(method, "org.springframework.context.annotation.Bean");
            if (beanAnno == null) continue;

            PsiType returnType = method.getReturnType();
            if (returnType == null) continue;

            PsiClass returnClass = resolveClassFromType(returnType);
            if (returnClass == null) continue;

            String returnQName = returnClass.getQualifiedName();
            if (returnQName == null || returnQName.startsWith("java.")) continue;

            String customName = extractBeanAnnotationName(beanAnno);
            if (customName == null) customName = method.getName();

            String dedupKey = clazz.getQualifiedName() + "#" + method.getName();
            if (!dedupKeys.add(dedupKey)) continue;

            BeanInfo beanInfo = new BeanInfo(returnClass.getName(), dedupKey, returnClass, "@Bean");
            beanInfo.setInjectionType(returnClass.getName(), returnQName);
            beanInfo.setCustomBeanName(customName);
            result.add(beanInfo);
        }
    }

    // ======================== 类级别 Bean 添加 ========================

    private static void addClassBean(PsiClass clazz, List<BeanInfo> result, Set<String> dedupKeys) {
        String qn = clazz.getQualifiedName();
        if (qn == null || !dedupKeys.add(qn)) return;

        BeanInfo bi = new BeanInfo(clazz.getName(), qn, clazz, determineBeanType(clazz));
        bi.setCustomBeanName(extractAnnotationValue(clazz));
        resolveInjectionInterface(clazz, bi);
        result.add(bi);
    }

    // ======================== 工具方法 ========================

    private static PsiAnnotation findAnnotation(PsiMethod method, String fqn) {
        PsiModifierList ml = method.getModifierList();
        if (ml == null) return null;
        for (PsiAnnotation a : ml.getAnnotations()) {
            if (fqn.equals(a.getQualifiedName())) return a;
        }
        return null;
    }

    private static PsiClass findContainingClass(PsiElement element) {
        if (element instanceof PsiClass) return (PsiClass) element;
        PsiElement parent = element.getParent();
        while (parent != null) {
            if (parent instanceof PsiClass) return (PsiClass) parent;
            parent = parent.getParent();
        }
        return null;
    }

    private static boolean isValidBean(PsiClass clazz) {
        if (!clazz.isInterface() && clazz.hasModifierProperty("abstract")) return false;
        if (clazz instanceof PsiAnonymousClass) return false;
        String qn = clazz.getQualifiedName();
        return qn != null && !qn.startsWith("java.") && !qn.startsWith("javax.");
    }

    // ======================== 注解值提取 ========================

    private static String extractAnnotationValue(PsiClass clazz) {
        for (PsiAnnotation a : clazz.getAnnotations()) {
            String v = extractStringAttribute(a, "value");
            if (v != null) return v;
        }
        return null;
    }

    private static String extractBeanAnnotationName(PsiAnnotation beanAnno) {
        String n = extractStringAttribute(beanAnno, "name");
        return n != null ? n : extractStringAttribute(beanAnno, "value");
    }

    private static String extractStringAttribute(PsiAnnotation annotation, String attr) {
        PsiAnnotationMemberValue val = annotation.findAttributeValue(attr);
        if (val instanceof PsiLiteralExpression) {
            Object v = ((PsiLiteralExpression) val).getValue();
            if (v instanceof String && !((String) v).isEmpty()) return (String) v;
        }
        return null;
    }

    // ======================== 类型解析 ========================

    /** 使用精确匹配（endsWith）替代宽松的 contains，防止 ControllerHelper 被误判为 Controller */
    private static String determineBeanType(PsiClass clazz) {
        for (PsiAnnotation a : clazz.getAnnotations()) {
            String qn = a.getQualifiedName();
            if (qn == null) continue;
            if (qn.endsWith("Controller") || qn.endsWith("RestController")) return "Controller";
            if (qn.endsWith("Service")) return "Service";
            if (qn.endsWith("Repository")) return "Repository";
            if (qn.endsWith("Configuration")) return "Configuration";
        }
        return "Component";
    }

    private static PsiClass resolveClassFromType(PsiType type) {
        if (type instanceof PsiClassType) {
            PsiClass resolved = ((PsiClassType) type).resolve();
            if (resolved != null) return resolved;
            return ((PsiClassType) type).rawType().resolve();
        }
        if (type instanceof PsiArrayType) {
            return resolveClassFromType(((PsiArrayType) type).getComponentType());
        }
        return null;
    }

    // ======================== 接口解析 ========================

    private static void resolveInjectionInterface(PsiClass clazz, BeanInfo beanInfo) {
        PsiClass[] ifaces = clazz.getInterfaces();
        if (ifaces.length == 0) return;

        List<PsiClass> bizList = new ArrayList<>();
        for (PsiClass i : ifaces) {
            String n = i.getQualifiedName();
            if (n != null && !n.startsWith("java.") && !n.startsWith("javax.")) bizList.add(i);
        }
        if (bizList.isEmpty()) return;

        if (bizList.size() == 1) {
            PsiClass i = bizList.get(0);
            beanInfo.setInjectionType(i.getName(), i.getQualifiedName());
            return;
        }

        String cn = clazz.getName();
        if (cn == null) return;
        for (PsiClass i : bizList) {
            String in = i.getName();
            if (in == null) continue;
            if (cn.endsWith("Impl") && cn.substring(0, cn.length() - 4).equals(in)
                || in.startsWith("I") && in.substring(1).equals(cn)
                || cn.startsWith(in)) {
                beanInfo.setInjectionType(in, i.getQualifiedName());
                return;
            }
        }
    }

    // ======================== @Qualifier 冲突检测 ========================

    private static void detectAndMarkQualifierConflicts(List<BeanInfo> beans) {
        // 按注入类型（接口名/类名）分组，检测同一注入类型下是否有多个实现
        Map<String, List<BeanInfo>> byInjectionType = new HashMap<>();
        for (BeanInfo b : beans) {
            byInjectionType.computeIfAbsent(b.getInjectionTypeSimpleName(), k -> new ArrayList<>()).add(b);
        }
        for (List<BeanInfo> group : byInjectionType.values()) {
            if (group.size() <= 1) continue;
            // 同一注入类型有多个 Bean 实现 → 需要 @Qualifier 区分
            for (BeanInfo b : group) {
                b.setRequiresQualifier(true);
                // qualifier 值使用 Spring Bean 名：优先自定义名 → 否则基于 bean 类名（非注入类型名）
                String qualifier = b.getCustomBeanName();
                if (qualifier == null || qualifier.isEmpty()) {
                    qualifier = com.xiaolin.beanInjector.util.BeanNameGenerator.generateFieldName(b.getSimpleName());
                }
                b.setQualifierValue(validateQualifier(qualifier, b.getSimpleName()));
            }
        }
    }

    /** 验证 qualifier 值是否为有效 Spring bean 名；无效则退回类名策略生成的名称 */
    private static String validateQualifier(String qualifier, String fallbackSimpleName) {
        if (qualifier == null || qualifier.isEmpty()) return fallbackSimpleName;
        // Spring bean 名允许字母、数字、下划线、连字符，但不能以数字开头
        if (!Character.isLetter(qualifier.charAt(0))) {
            return com.xiaolin.beanInjector.util.BeanNameGenerator.generateFieldName(fallbackSimpleName);
        }
        for (int i = 0; i < qualifier.length(); i++) {
            char c = qualifier.charAt(i);
            if (!Character.isLetterOrDigit(c) && c != '_' && c != '-') {
                return com.xiaolin.beanInjector.util.BeanNameGenerator.generateFieldName(fallbackSimpleName);
            }
        }
        return qualifier;
    }
}
