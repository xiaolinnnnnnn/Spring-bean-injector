package com.xiaolin.beanInjector.util;

import java.beans.Introspector;

/**
 * Bean 名称生成器 — 参考 Spring Framework {@code AnnotationBeanNameGenerator} 设计思路
 *
 * <h3>命名策略</h3>
 * <ul>
 *   <li><b>I_PREFIX_AWARE</b>（默认）：若类名以大写 "I" 开头且第二个字符是大写字母，
 *       则去掉前缀 "I"，再对剩余部分执行标准 JavaBeans 命名。适用于 {@code IUserService → userService}</li>
 *   <li><b>STANDARD</b>：直接使用 {@link Introspector#decapitalize(String)} 进行标准 JavaBeans 命名</li>
 * </ul>
 *
 * <h3>JavaBeans 命名规则（Introspector.decapitalize）</h3>
 * 当类名前两个（或更多）字符均为大写时，保持原名不变；否则仅将首字母转为小写。
 * <pre>
 *   URLHandler   → URLHandler  （U,R,L 连续大写）
 *   MyBatisConfig → myBatisConfig （仅 M 大写，第二个 y 小写）
 *   DAOImpl      → DAOImpl     （D,A,O 连续大写）
 * </pre>
 *
 * @see Introspector#decapitalize(String)
 */
public final class BeanNameGenerator {

    /** 默认命名策略 */
    public static final Strategy DEFAULT_STRATEGY = Strategy.I_PREFIX_AWARE;

    /**
     * 命名策略枚举
     */
    public enum Strategy {
        /** 标准 JavaBeans 命名规则 */
        STANDARD,
        /** 识别 "I" 前缀接口实现类约定（IUserService → userService） */
        I_PREFIX_AWARE
    }

    /** 支持动态切换默认策略（通过 IDE 设置） */
    private static volatile Strategy globalStrategy = Strategy.I_PREFIX_AWARE;

    private BeanNameGenerator() {}

    /** 设置全局默认策略 */
    public static void setGlobalStrategy(Strategy strategy) {
        if (strategy != null) globalStrategy = strategy;
    }

    /** 获取当前全局策略 */
    public static Strategy getGlobalStrategy() {
        return globalStrategy;
    }

    /**
     * 使用命名优先级生成字段名：优先使用注解显式配置的自定义名称，
     * 否则退回到基于类名的智能命名策略。
     *
     * @param customName 注解中显式配置的名称（如 @Bean("xxx")），可为 null
     * @param className  类简单名称（备用）
     * @return 字段名
     */
    public static String generateFieldName(String customName, String className) {
        if (customName != null && !customName.isEmpty()) {
            return validateAndSanitize(customName, className);
        }
        return generateFieldName(className);
    }

    /**
     * 校验自定义名称是否为合法 Java 标识符。如果不合法，
     * 将非法字符替换为下划线后返回；如果替换后仍不合法则退回类名策略。
     */
    private static String validateAndSanitize(String name, String fallbackClassName) {
        if (name == null || name.isEmpty()) return generateFieldName(fallbackClassName);

        // 快速路径：已经是合法的 Java 标识符
        if (Character.isJavaIdentifierStart(name.charAt(0))) {
            boolean valid = true;
            for (int i = 1; i < name.length(); i++) {
                if (!Character.isJavaIdentifierPart(name.charAt(i))) {
                    valid = false;
                    break;
                }
            }
            if (valid) return name;
        }

        // 清理非法字符
        StringBuilder sb = new StringBuilder(name.length());
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (i == 0 ? Character.isJavaIdentifierStart(c) : Character.isJavaIdentifierPart(c)) {
                sb.append(c);
            } else {
                sb.append('_');
            }
        }
        String sanitized = sb.toString();
        if (sanitized.isEmpty() || !Character.isJavaIdentifierStart(sanitized.charAt(0))) {
            return generateFieldName(fallbackClassName);
        }
        return sanitized;
    }

    /**
     * 使用默认策略生成字段名（无自定义名称的快速路径）
     */
    public static String generateFieldName(String className) {
        return generateFieldName(className, DEFAULT_STRATEGY);
    }

    /**
     * 使用指定策略生成字段名
     *
     * @param className 类名（简单名称，不含包名）
     * @param strategy  命名策略
     * @return 字段名字符串；null 或空字符串输入返回 ""
     */
    public static String generateFieldName(String className, Strategy strategy) {
        if (className == null || className.isEmpty()) {
            return "";
        }

        String name = className;

        // Step 1: 按策略预处理（如剥离 "I" 前缀）
        if (strategy == Strategy.I_PREFIX_AWARE) {
            name = handleIPrefix(name);
        }

        // Step 2: 极端短名称处理
        if (name.length() == 1) {
            return name.toLowerCase();
        }

        // Step 3: 标准 JavaBeans 命名
        return Introspector.decapitalize(name);
    }

    /**
     * "I" 前缀处理：当类名以大写 "I" 开头且第二个字符为大写字母时，
     * 视为接口实现类命名约定，剥离前缀 "I"。
     *
     * <pre>
     *   IUserService → UserService （剥离 I）
     *   I18nUtil    → I18nUtil    （第二个字符 '1' 不是大写字母，保留 I）
     *   Ia          → Ia          （第二个字符 'a' 不是大写字母，保留 I）
     * </pre>
     */
    private static String handleIPrefix(String className) {
        if (className.length() > 1
            && className.charAt(0) == 'I'
            && Character.isUpperCase(className.charAt(1))) {
            return className.substring(1);
        }
        return className;
    }
}
