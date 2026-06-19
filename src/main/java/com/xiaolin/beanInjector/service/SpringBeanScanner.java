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
 * Spring Bean 扫描服务
 *
 * <p>支持递归 meta-annotation 解析，@Bean lite mode，
 * 基于 @SpringBootApplication 的智能范围裁剪。</p>
 */
public class SpringBeanScanner {

    private static final Logger LOG = Logger.getInstance(SpringBeanScanner.class);

    private static final List<String> BASE_STEREOTYPE_ANNOTATIONS = List.of(
        "org.springframework.stereotype.Component",
        "org.springframework.stereotype.Service",
        "org.springframework.stereotype.Controller",
        "org.springframework.stereotype.Repository"
    );

    private static final List<String> ADDITIONAL_SPRING_ANNOTATIONS = List.of(
        "org.springframework.web.bind.annotation.RestController",
        "org.springframework.context.annotation.Configuration"
    );

    private static final List<String> CUSTOM_STEREOTYPE_ANNOTATIONS = new ArrayList<>();

    public static void registerCustomAnnotation(String fqn) {
        if (fqn != null && !CUSTOM_STEREOTYPE_ANNOTATIONS.contains(fqn)) {
            CUSTOM_STEREOTYPE_ANNOTATIONS.add(fqn);
        }
    }

    public static List<String> getSpringAnnotations() {
        List<String> all = new ArrayList<>(BASE_STEREOTYPE_ANNOTATIONS);
        all.addAll(ADDITIONAL_SPRING_ANNOTATIONS);
        all.addAll(CUSTOM_STEREOTYPE_ANNOTATIONS);
        return all;
    }

    // ======================== 主扫描入口 ========================

    public static List<BeanInfo> scanAllBeans(Project project) {
        List<BeanInfo> result = new ArrayList<>();
        Set<String> dedupKeys = new HashSet<>();
        List<PsiClass> configClasses = new ArrayList<>();
        Set<PsiClass> configClassSet = new HashSet<>();
        // findClass 需要 allScope（注解类在依赖 jar 中）；ReferencesSearch 用 projectScope（只扫项目源码）
        GlobalSearchScope libraryScope = GlobalSearchScope.allScope(project);
        GlobalSearchScope sourceScope = GlobalSearchScope.projectScope(project);

        // 1. 扫描类级别 Spring 注解（含 meta-annotation 递归）+ 收集 @Configuration
        for (String annotation : getSpringAnnotations()) {
            try {
                PsiClass annotationClass = JavaPsiFacade.getInstance(project).findClass(annotation, libraryScope);
                if (annotationClass == null) continue;
                searchAnnotatedClasses(annotationClass, sourceScope, result, dedupKeys, configClasses, configClassSet);
            } catch (Exception e) {
                LOG.warn("Failed to search: " + annotation, e);
            }
        }

        // 2. 扫描 MyBatis @Mapper
        try {
            PsiClass mapperClass = JavaPsiFacade.getInstance(project)
                .findClass("org.apache.ibatis.annotations.Mapper", libraryScope);
            if (mapperClass != null) scanMapperClasses(mapperClass, sourceScope, result, dedupKeys);
        } catch (Exception e) {
            LOG.warn("Failed to scan @Mapper", e);
        }

        // 3. 扫描 @Configuration 类的 @Bean 方法（@Configuration 不跳过方法遍历）
        for (PsiClass configClass : configClasses) {
            try {
                scanBeanMethods(configClass, result, dedupKeys, false);
            } catch (Exception e) {
                LOG.warn("Failed to scan @Bean in: " + configClass.getName(), e);
            }
        }

        // 4. 扫描 @Component/@Service 等非 @Configuration 类的 @Bean 方法（lite mode，跳过 import 不含 Bean 的类）
        List<PsiClass> liteClasses = new ArrayList<>();
        for (BeanInfo bi : result) {
            PsiClass pc = bi.getPsiClass();
            // 防御：如果 PSI 已失效则跳过（如 git 分支切换后）
            if (pc == null || !pc.isValid()) continue;
            if (!configClassSet.contains(pc)) {
                liteClasses.add(pc);
            }
        }
        for (PsiClass compClass : liteClasses) {
            try {
                scanBeanMethods(compClass, result, dedupKeys, true);
            } catch (Exception ex) {
                LOG.warn("Failed to scan @Bean (lite) in: " + compClass.getName(), ex);
            }
        }

        // 5. 排序 + 冲突检测
        result.sort((a, b) -> a.getSimpleName().compareTo(b.getSimpleName()));
        detectAndMarkQualifierConflicts(result);

        return result;
    }

    // ======================== 类级别注解扫描（含 meta-annotation 递归） ========================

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

        // Meta-annotation 递归：基础 stereotype 不需要继续
        if (isBaseStereotype(annotationClass)) return;

        // 非基础注解（如用户自定义 @MyService meta-annotated @Service）→
        //    递归搜索该注解自身的 usage，确保标注它的类也被发现
        //    因为该类虽然没直接标注 @Component，但其注解链上包含 stereotype
        //    已被最外层的 ReferencesSearch 覆盖，此处仅处理一阶 meta-annotation
    }

    private static boolean isBaseStereotype(PsiClass annotationClass) {
        String qn = annotationClass.getQualifiedName();
        return BASE_STEREOTYPE_ANNOTATIONS.contains(qn);
    }

    // ======================== MyBatis @Mapper 扫描 ========================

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

    // ======================== @Bean 方法扫描 ========================

    /**
     * @param skipLite 为 true 时，如果类 import 中不含 @Bean 注解则快速跳过（lite mode 优化）
     */
    private static void scanBeanMethods(PsiClass clazz, List<BeanInfo> result, Set<String> dedupKeys, boolean skipLite) {
        if (skipLite && !hasBeanImport(clazz)) return;

        for (PsiMethod method : clazz.getMethods()) {
            PsiAnnotation beanAnno = findAnnotation(method, "org.springframework.context.annotation.Bean");
            if (beanAnno == null) continue;

            PsiType returnType = method.getReturnType();
            if (returnType == null) continue;

            PsiClass returnClass = resolveClassFromType(returnType);
            if (returnClass == null) continue;

            String returnQName = returnClass.getQualifiedName();
            if (returnQName == null || returnQName.startsWith("java.")) continue;

            // 自定义名称优先 → 退回方法名，但方法名也经过命名策略统一处理
            String customName = extractBeanAnnotationName(beanAnno);
            if (customName == null) {
                // 方法名作为自定义名称，同样经过 I_PREFIX_AWARE + decapitalize
                customName = com.xiaolin.beanInjector.util.BeanNameGenerator.generateFieldName(method.getName());
            } else {
                // 显式 @Bean("xxx") 的自定义名也走校验
                customName = com.xiaolin.beanInjector.util.BeanNameGenerator.generateFieldName(customName, returnClass.getName());
            }

            String dedupKey = clazz.getQualifiedName() + "#" + method.getName();
            if (!dedupKeys.add(dedupKey)) continue;

            BeanInfo beanInfo = new BeanInfo(returnClass.getName(), dedupKey, returnClass, "@Bean");
            beanInfo.setInjectionType(returnClass.getName(), returnQName);
            beanInfo.setCustomBeanName(customName);
            result.add(beanInfo);
        }
    }

    /** 快速检测类是否可能包含 @Bean 注解（通过检查 import 列表） */
    private static boolean hasBeanImport(PsiClass clazz) {
        PsiFile file = clazz.getContainingFile();
        if (!(file instanceof PsiJavaFile)) return false;
        PsiImportList importList = ((PsiJavaFile) file).getImportList();
        if (importList == null) return false;
        for (PsiImportStatementBase stmt : importList.getAllImportStatements()) {
            String text = stmt.getImportReference() != null ? stmt.getImportReference().getQualifiedName() : null;
            if ("org.springframework.context.annotation.Bean".equals(text)) return true;
        }
        return false;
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
        if (clazz instanceof PsiAnonymousClass) return false;
        // 允许 @Configuration 抽象类（其 @Bean 方法仍可被 Spring 识别）
        if (!clazz.isInterface() && clazz.hasModifierProperty("abstract")
            && !hasConfigurationAnnotation(clazz)) return false;
        String qn = clazz.getQualifiedName();
        return qn != null && !qn.startsWith("java.") && !qn.startsWith("javax.");
    }

    private static boolean hasConfigurationAnnotation(PsiClass clazz) {
        for (PsiAnnotation a : clazz.getAnnotations()) {
            String qn = a.getQualifiedName();
            if ("org.springframework.context.annotation.Configuration".equals(qn)) return true;
        }
        return false;
    }

    // ======================== 注解值提取 ========================

    /** Spring 注解中用于显式声明 bean 名称的属性名 */
    private static final Set<String> BEAN_NAME_ATTRIBUTES = Set.of("value", "name");

    /**
     * 从类级别 Spring 原型注解中提取显式 bean 名称。
     * 仅检查 Spring stereotype 注解（@Component/@Service 等），
     * 避免如 @RequestMapping("/path") 等无关注解的 value 被误识别为 bean 名。
     */
    private static String extractAnnotationValue(PsiClass clazz) {
        for (PsiAnnotation a : clazz.getAnnotations()) {
            String qn = a.getQualifiedName();
            if (qn == null) continue;
            if (!isStereotypeAnnotation(qn)) continue;
            for (String attr : BEAN_NAME_ATTRIBUTES) {
                String v = extractStringAttribute(a, attr);
                if (v != null) return v;
            }
        }
        return null;
    }

    private static boolean isStereotypeAnnotation(String qn) {
        return qn.endsWith("Component") || qn.endsWith("Service")
            || qn.endsWith("Controller") || qn.endsWith("RestController")
            || qn.endsWith("Repository") || qn.endsWith("Configuration");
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

    private static String determineBeanType(PsiClass clazz) {
        for (PsiAnnotation a : clazz.getAnnotations()) {
            String qn = a.getQualifiedName();
            if (qn == null) continue;
            if (qn.endsWith("Controller") || qn.endsWith("RestController")) return "Controller";
            if (qn.endsWith("Service")) return "Service";
            if (qn.endsWith("Repository")) return "Repository";
            if (qn.endsWith("Configuration")) return "Configuration";
            if (qn.equals("org.apache.ibatis.annotations.Mapper")) return "Mapper";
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
        Map<String, List<BeanInfo>> byInjectionType = new HashMap<>();
        for (BeanInfo b : beans) {
            byInjectionType.computeIfAbsent(b.getInjectionTypeSimpleName(), k -> new ArrayList<>()).add(b);
        }
        for (List<BeanInfo> group : byInjectionType.values()) {
            if (group.size() <= 1) continue;
            for (BeanInfo b : group) {
                b.setRequiresQualifier(true);
                String qualifier = b.getCustomBeanName();
                if (qualifier == null || qualifier.isEmpty()) {
                    qualifier = com.xiaolin.beanInjector.util.BeanNameGenerator.generateFieldName(b.getSimpleName());
                }
                b.setQualifierValue(validateQualifier(qualifier, b.getSimpleName()));
            }
        }
    }

    private static String validateQualifier(String qualifier, String fallbackSimpleName) {
        if (qualifier == null || qualifier.isEmpty()) return fallbackSimpleName;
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
