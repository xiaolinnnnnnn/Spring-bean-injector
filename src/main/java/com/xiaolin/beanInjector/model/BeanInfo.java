package com.xiaolin.beanInjector.model;

import com.intellij.psi.PsiClass;

import java.beans.Introspector;

/**
 * Bean 信息模型类
 * 用于存储 Spring Bean 的相关信息，包括类名、全限定名、类型等
 */
public class BeanInfo {
    
    /**
     * Bean 的简单名称（不带包名）
     */
    private final String simpleName;
    
    /**
     * Bean 的全限定名（带包名）
     */
    private final String qualifiedName;
    
    /**
     * Bean 所在的 PsiClass 对象
     */
    private final PsiClass psiClass;
    
    /**
     * Bean 的类型（如 Component、Service、Controller 等）
     */
    private final String beanType;

    /**
     * 是否需要添加 @Qualifier 注解（当存在同简单名的多个 Bean 时为 true）
     */
    private boolean requiresQualifier;
    private String qualifierValue;

    /**
     * 构造函数
     * @param simpleName Bean 的简单名称
     * @param qualifiedName Bean 的全限定名
     * @param psiClass Bean 所在的 PsiClass
     * @param beanType Bean 的类型
     */
    public BeanInfo(String simpleName, String qualifiedName, PsiClass psiClass, String beanType) {
        this.simpleName = simpleName;
        this.qualifiedName = qualifiedName;
        this.psiClass = psiClass;
        this.beanType = beanType;
    }
    
    /**
     * 获取 Bean 的简单名称（首字母小写）
     * 用于字段注入时的变量名
     * @return 首字母小写的简单名称
     */
    public String getFieldName() {
        if (simpleName == null || simpleName.isEmpty()) {
            return "";
        }
        return Introspector.decapitalize(simpleName);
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
    
    /**
     * 重写 toString 方法，用于在搜索框中显示
     * @return Bean 的显示文本
     */
    @Override
    public String toString() {
        if (requiresQualifier) {
            return String.format("%s (%s) - %s [@Qualifier(\"%s\")]", simpleName, beanType, qualifiedName, qualifierValue);
        }
        return String.format("%s (%s) - %s", simpleName, beanType, qualifiedName);
    }
}
