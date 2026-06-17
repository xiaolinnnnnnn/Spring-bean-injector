package com.xiaolin.beanInjector.util;

import com.xiaolin.beanInjector.util.BeanNameGenerator.Strategy;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("BeanNameGenerator")
class BeanNameGeneratorTest {

    // ======================== null / empty / single-char ========================

    @Test
    @DisplayName("null → \"\"")
    void nullInput() {
        assertEquals("", BeanNameGenerator.generateFieldName(null));
    }

    @Test
    @DisplayName("empty string → \"\"")
    void emptyInput() {
        assertEquals("", BeanNameGenerator.generateFieldName(""));
    }

    @ParameterizedTest(name = "\"{0}\" → \"{1}\"")
    @CsvSource(delimiter = '→', textBlock = """
        A         → a
        I         → i
        a         → a
        i         → i
        X         → x
        Z         → z
        """)
    @DisplayName("单字符 → 小写")
    void singleChar(String input, String expected) {
        assertEquals(expected, BeanNameGenerator.generateFieldName(input));
    }

    // ======================== STANDARD strategy ========================

    @Nested
    @DisplayName("STANDARD 策略")
    class StandardStrategy {

        @ParameterizedTest(name = "\"{0}\" → \"{1}\"")
        @CsvSource(delimiter = '→', textBlock = """
            UserService            → userService
            orderController        → orderController
            OrderController        → orderController
            Ab                     → ab
            AB                     → AB
            Abc                    → abc
            myField                → myField
            XMLParser              → XMLParser
            URLHandler             → URLHandler
            MyBatisConfig          → myBatisConfig
            DAOImpl                → DAOImpl
            BaseDAO                → baseDAO
            ABC                    → ABC
            ABCD                   → ABCD
            A                      → a
            AB                     → AB
            """)
        @DisplayName("标准 JavaBeans 命名（Introspector.decapitalize）")
        void standardNaming(String input, String expected) {
            assertEquals(expected, BeanNameGenerator.generateFieldName(input, Strategy.STANDARD));
        }

        @Test
        @DisplayName("STANDARD 策略不剥离 I 前缀")
        void standardStrategyDoesNotStripIPrefix() {
            assertEquals("IUserService", BeanNameGenerator.generateFieldName("IUserService", Strategy.STANDARD));
            assertEquals("IOrderRepository", BeanNameGenerator.generateFieldName("IOrderRepository", Strategy.STANDARD));
        }
    }

    // ======================== I_PREFIX_AWARE strategy ========================

    @Nested
    @DisplayName("I_PREFIX_AWARE 策略（默认）")
    class IPrefixAwareStrategy {

        @ParameterizedTest(name = "\"{0}\" → \"{1}\"")
        @CsvSource(delimiter = '→', textBlock = """
            IUserService           → userService
            IOrderRepository       → orderRepository
            IProductController     → productController
            IConfig                → config
            IMyBatisConfig         → myBatisConfig
            IURLHandler            → URLHandler
            IXMLParser             → XMLParser
            IDAOImpl               → DAOImpl
            IBaseDAO               → baseDAO
            """)
        @DisplayName("I 前缀 + 大写第二字符 → 剥离 I")
        void stripsIPrefix(String input, String expected) {
            assertEquals(expected, BeanNameGenerator.generateFieldName(input));
        }

        @ParameterizedTest(name = "\"{0}\" → \"{1}\"")
        @CsvSource(delimiter = '→', textBlock = """
            I18nUtil               → i18nUtil
            I18NUtil               → i18NUtil
            I2cService             → i2cService
            Ia                     → ia
            Iabc                   → iabc
            iUserService           → iUserService
            i                       → i
            """)
        @DisplayName("第二字符非大写字母 → 不剥离 I，直接 decapitalize")
        void preservesIPrefixWhenSecondCharNotUppercase(String input, String expected) {
            assertEquals(expected, BeanNameGenerator.generateFieldName(input));
        }

        @ParameterizedTest(name = "\"{0}\" → \"{1}\"")
        @CsvSource(delimiter = '→', textBlock = """
            IA                     → a
            IB                     → b
            IX                     → x
            IAB                    → AB
            """)
        @DisplayName("I 前缀 + 大写第二字符（短名称）")
        void shortNamesWithIPrefix(String input, String expected) {
            assertEquals(expected, BeanNameGenerator.generateFieldName(input));
        }

        @Test
        @DisplayName("I 前缀单字符 → 小写")
        void singleI() {
            assertEquals("i", BeanNameGenerator.generateFieldName("I"));
        }

        @Test
        @DisplayName("无 I 前缀时行为与 STANDARD 一致")
        void sameAsStandardWithoutIPrefix() {
            assertEquals(
                BeanNameGenerator.generateFieldName("UserService", Strategy.STANDARD),
                BeanNameGenerator.generateFieldName("UserService")
            );
            assertEquals(
                BeanNameGenerator.generateFieldName("URLHandler", Strategy.STANDARD),
                BeanNameGenerator.generateFieldName("URLHandler")
            );
            assertEquals(
                BeanNameGenerator.generateFieldName("MyBatisConfig", Strategy.STANDARD),
                BeanNameGenerator.generateFieldName("MyBatisConfig")
            );
            assertEquals(
                BeanNameGenerator.generateFieldName("DAOImpl", Strategy.STANDARD),
                BeanNameGenerator.generateFieldName("DAOImpl")
            );
        }
    }

    // ======================== 跨策略一致性 ========================

    @Nested
    @DisplayName("跨策略比对")
    class CrossStrategy {

        @Test
        @DisplayName("无 I 前缀时两种策略输出一致")
        void bothStrategiesSameForNonIPrefix() {
            String[] names = { "UserService", "URLHandler", "DAOImpl", "MyBatisConfig",
                               "OrderController", "AB", "X", "myField" };
            for (String name : names) {
                assertEquals(
                    BeanNameGenerator.generateFieldName(name, Strategy.STANDARD),
                    BeanNameGenerator.generateFieldName(name, Strategy.I_PREFIX_AWARE),
                    "Mismatch for: " + name
                );
            }
        }

        @Test
        @DisplayName("I 前缀时两种策略输出不同")
        void strategiesDifferForIPrefix() {
            String standard = BeanNameGenerator.generateFieldName("IUserService", Strategy.STANDARD);
            String iAware = BeanNameGenerator.generateFieldName("IUserService", Strategy.I_PREFIX_AWARE);
            assertEquals("IUserService", standard);
            assertEquals("userService", iAware);
        }
    }

    // ======================== 回归：与现有注入逻辑兼容 ========================

    @Nested
    @DisplayName("回归兼容性")
    class RegressionCompatibility {

        @ParameterizedTest(name = "\"{0}\" → \"{1}\"")
        @CsvSource(delimiter = '→', textBlock = """
            UserService            → userService
            OrderController        → orderController
            MyBatisConfig          → myBatisConfig
            URLHandler             → URLHandler
            DAOImpl                → DAOImpl
            IUserService           → userService
            """)
        @DisplayName("常规 Spring Bean 类名 → 字段名")
        void springBeanNaming(String className, String expectedFieldName) {
            assertEquals(expectedFieldName, BeanNameGenerator.generateFieldName(className));
        }

        @Test
        @DisplayName("I 前缀 + 单个接口实现 → 注入类型为接口 → 字段名跟随接口")
        void injectionTypeIsInterface() {
            // 模拟 IUserService 实现类被解析为注入接口 UserService 后
            String injectionTypeSimpleName = "UserService";
            assertEquals("userService", BeanNameGenerator.generateFieldName(injectionTypeSimpleName));
        }

        @Test
        @DisplayName("I 前缀 + 无接口 → 注入类型为实现类 → 字段名按规则生成")
        void injectionTypeIsImplClass() {
            // 模拟没有匹配接口，注入类型为实现类自身
            assertEquals("i18nUtil", BeanNameGenerator.generateFieldName("I18nUtil"));
        }
    }
}
