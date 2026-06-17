package com.xiaolin.beanInjector.model;

import com.intellij.psi.PsiClass;
import com.xiaolin.beanInjector.util.BeanNameGenerator;

/**
 * Bean 信息模型类
 * 用于存储 Spring Bean 的相关信息，包括类名、全限定名、类型等
 *
 * 设计说明：
 * - simpleName/qualifiedName 始终指向 Bean 实现类本身（用于搜索、去重、显示）
 * - injectionTypeSimpleName/injectionTypeQualifiedName 指向注入时使用的类型
 *   如果 Bean 实现了唯一非 JDK 接口，则注入类型为该接口；否则为 Bean 实现类自身
 */
public class BeanInfo {

    /** Bean 实现类的简单名称 */
    private final String simpleName;
    /** Bean 实现类的全限定名 */
    private final String qualifiedName;
    /** Bean 所在的 PsiClass 对象 */
    private final PsiClass psiClass;
    /** Bean 的类型（Service/Controller/Repository/Component/Mapper） */
    private final String beanType;
    /** 注入时使用的简单名称（接口名或类名） */
    private String injectionTypeSimpleName;
    /** 注入时使用的全限定名（接口名或类名） */
    private String injectionTypeQualifiedName;

    /** 注解中显式配置的自定义 Bean 名称（@Bean("xxx")、@Component("xxx") 等）；null 表示未配置 */
    private String customBeanName;
    private boolean requiresQualifier;
    private String qualifierValue;

    public BeanInfo(String simpleName, String qualifiedName, PsiClass psiClass, String beanType) {
        this.simpleName = simpleName;
        this.qualifiedName = qualifiedName;
        this.psiClass = psiClass;
        this.beanType = beanType;
        this.injectionTypeSimpleName = simpleName;
        this.injectionTypeQualifiedName = qualifiedName;
    }

    /** 设置注解中显式配置的自定义 Bean 名称 */
    public void setCustomBeanName(String customBeanName) {
        this.customBeanName = customBeanName;
    }

    public String getCustomBeanName() {
        return customBeanName;
    }

    /**
     * 设置注入时使用的类型（当 Bean 实现了接口时由 Scanner 调用）
     */
    public void setInjectionType(String interfaceSimpleName, String interfaceQualifiedName) {
        this.injectionTypeSimpleName = interfaceSimpleName;
        this.injectionTypeQualifiedName = interfaceQualifiedName;
    }

    /**
     * 获取字段名：优先使用注解自定义名称 → 否则退回到基于注入类型简单名称的智能命名
     */
    public String getFieldName() {
        return BeanNameGenerator.generateFieldName(customBeanName, injectionTypeSimpleName);
    }

    // Getters

    public String getSimpleName() {
        return simpleName;
    }

    public String getQualifiedName() {
        return qualifiedName;
    }

    public PsiClass getPsiClass() {
        return psiClass;
    }

    public String getBeanType() {
        return beanType;
    }

    public String getInjectionTypeSimpleName() {
        return injectionTypeSimpleName;
    }

    public String getInjectionTypeQualifiedName() {
        return injectionTypeQualifiedName;
    }

    public boolean requiresQualifier() {
        return requiresQualifier;
    }

    public void setRequiresQualifier(boolean requiresQualifier) {
        this.requiresQualifier = requiresQualifier;
    }

    public String getQualifierValue() {
        return qualifierValue;
    }

    public void setQualifierValue(String qualifierValue) {
        this.qualifierValue = qualifierValue;
    }

    @Override
    public String toString() {
        String base = simpleName;
        if (!simpleName.equals(injectionTypeSimpleName)) {
            base += " → " + injectionTypeSimpleName;
        }
        if (customBeanName != null && !customBeanName.isEmpty()) {
            base += " [@" + beanType + "(\"" + customBeanName + "\")]";
        }
        if (requiresQualifier) {
            return String.format("%s (%s) - %s [@Qualifier(\"%s\")]", base, beanType, qualifiedName, qualifierValue);
        }
        return String.format("%s (%s) - %s", base, beanType, qualifiedName);
    }
}
