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

    // ======================== 自定义名称优先级 ========================

    @Nested
    @DisplayName("命名优先级：自定义名称 > 类名策略")
    class CustomNamePriority {

        @ParameterizedTest(name = "custom=\"{0}\", class=\"{1}\" → \"{2}\"")
        @CsvSource(delimiter = '|', textBlock = """
            redisTemplate | RedisTemplate     | redisTemplate
            myService    | UserServiceImpl   | myService
                         | UserService       | userService
                         | IUserService      | userService
                         | URLHandler        | URLHandler
                         | DAOImpl           | DAOImpl
            myBean       | URLHandler        | myBean
            customName   | IOrderRepository  | customName
            test         |                   | test
            """)
        @DisplayName("自定义名称存在时直接使用；为 null/空时退回类名策略")
        void customNamePriority(String customName, String className, String expected) {
            assertEquals(expected, BeanNameGenerator.generateFieldName(customName, className));
        }
    }

    @Nested
    @DisplayName("@Bean/@Component/@Service 等注解自定义名称场景")
    class AnnotationCustomNames {

        @ParameterizedTest(name = "\"{0}\" @Bean(\"{1}\") → field \"{2}\"")
        @CsvSource(delimiter = '|', textBlock = """
            RedisTemplate | redisTemplate     | redisTemplate
            RedisTemplate |                   | redisTemplate
            DataSource    | dataSource        | dataSource
            DataSource    |                   | dataSource
            MyService     | customServiceName | customServiceName
            String        | greeting          | greeting
            """)
        @DisplayName("@Bean 方法：有自定义名 / 无自定义名（退回类名）")
        void beanMethodNaming(String className, String customName, String expected) {
            assertEquals(expected, BeanNameGenerator.generateFieldName(customName, className));
        }

        @ParameterizedTest(name = "\"{0}\" @Component(\"{1}\") → field \"{2}\"")
        @CsvSource(delimiter = '|', textBlock = """
            EmailService    | emailService    | emailService
            EmailService    |                 | emailService
            UserRepository  | userRepo        | userRepo
            UserRepository  |                 | userRepository
            OrderController |                 | orderController
            IOrderService   |                 | orderService
            URLHandler      |                 | URLHandler
            DAOImpl         |                 | DAOImpl
            MyBatisConfig   |                 | myBatisConfig
            """)
        @DisplayName("@Component/@Service/@Repository/@Controller：有自定义名 / 无自定义名（退回类名）")
        void componentNaming(String className, String customName, String expected) {
            assertEquals(expected, BeanNameGenerator.generateFieldName(customName, className));
        }
    }

    // ======================== 边界场景 ========================

    @Nested
    @DisplayName("边界场景")
    class EdgeCases {

        @Test
        @DisplayName("@Bean 名称为空字符串时退回类名")
        void emptyCustomNameFallsBack() {
            assertEquals("userService", BeanNameGenerator.generateFieldName("", "UserService"));
        }

        @Test
        @DisplayName("自定义名称和类名均为 null → \"\"")
        void bothNull() {
            assertEquals("", BeanNameGenerator.generateFieldName((String) null, (String) null));
        }

        @Test
        @DisplayName("仅自定义名称非空 → 使用自定义名称")
        void onlyCustomName() {
            assertEquals("myBean", BeanNameGenerator.generateFieldName("myBean", (String) null));
        }

        @Test
        @DisplayName("连续大写的类名 + 自定义名称")
        void upperCaseWithCustomName() {
            assertEquals("myHandler", BeanNameGenerator.generateFieldName("myHandler", "URLHandler"));
            assertEquals("URLHandler", BeanNameGenerator.generateFieldName(null, "URLHandler"));
            assertEquals("DAOImpl", BeanNameGenerator.generateFieldName(null, "DAOImpl"));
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
