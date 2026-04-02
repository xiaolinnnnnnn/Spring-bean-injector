# 如何正确安装和测试 Spring Boot Bean Injector 插件

## 问题诊断步骤

### 步骤 1：确认插件已安装
1. 打开 IDEA
2. 进入 `File -> Settings -> Plugins`
3. 点击 `Installed` 标签
4. 查找 "Spring Boot Bean Injector" 或 "xiaolin"
5. 确认插件已勾选（启用状态）

### 步骤 2：重新安装插件（如果找不到）
由于 Gradle 构建时文件被锁定，建议手动安装：

1. **关闭 IDEA**（重要！确保没有进程锁定文件）
2. **删除旧的沙箱目录**（如果存在）：
   ```
   D:\idea projects\test-demo\build\idea-sandbox
   ```
3. **重新编译插件**：
   - 打开命令提示符
   - 执行：`cd "D:\idea projects\test-demo"`
   - 执行：`D:\gradle-8.6\bin\gradle.bat clean buildPlugin`

4. **找到生成的插件包**：
   ```
   D:\idea projects\test-demo\build\distributions\test-demo-1.0-SNAPSHOT.zip
   ```

5. **安装到 IDEA**：
   - 打开 IntelliJ IDEA
   - 进入 `File -> Settings -> Plugins`
   - 点击齿轮图标 ⚙️
   - 选择 `Install Plugin from Disk...`
   - 选择上面的 zip 文件
   - 点击 OK 并重启 IDEA

### 步骤 3：验证插件功能

#### 方法 A：通过右键菜单
1. 打开您的 Spring Boot 项目
2. 打开一个 Java 类文件（例如某个 Service 或 Controller）
3. **将光标放在类体中**（注意：不要在方法内部）
4. 右键点击编辑区
5. 在菜单底部应该能看到 "Injecting a bean in Spring Boot"

#### 方法 B：通过主菜单
1. 打开 Java 类文件
2. 点击顶部菜单 `Code` 或 `Edit`
3. 查找 "Injecting a bean in Spring Boot"

#### 方法 C：通过快捷键搜索
1. 按两次 `Shift` 键
2. 输入 "Injecting a bean"
3. 如果能搜到，说明插件已正确加载

### 步骤 4：如果右键菜单仍然不显示

可能的原因和解决方案：

#### 原因 1：文件类型判断问题
**解决**：确保您正在编辑的是 `.java` 文件，而不是：
- 编译后的 `.class` 文件（反编译视图）
- 其他类型的文件（XML、properties 等）

#### 原因 2：光标位置不对
**解决**：确保光标在类定义内部，例如：
```java
package com.example.demo;

@Service
public class MyService {  // <-- 光标应该在这个类的内部
    
    // 在这里右键 ✓
    
    public void doSomething() {
        // 不要在方法内部右键 ✗
    }
}
```

#### 原因 3：IDEA 缓存问题
**解决**：清除缓存并重启
1. `File -> Invalidate Caches / Restart`
2. 勾选所有选项
3. 点击 `Invalidate and Restart`

#### 原因 4：插件冲突
**解决**：检查是否有其他插件冲突
1. `File -> Settings -> Plugins`
2. 临时禁用其他可能影响右键菜单的插件
3. 重启 IDEA 测试

### 步骤 5：查看日志排查问题

如果以上方法都不行，查看 IDEA 日志：

1. **打开日志目录**：
   - `Help -> Show Log in Explorer`
   
2. **查找相关错误**：
   - 打开 `idea.log`
   - 搜索 "SpringBeanInject" 或 "Bean Injector"
   - 查看是否有异常信息

3. **分享错误信息**：
   - 如果找到相关错误，请复制错误堆栈
   - 这有助于定位问题

## 快速测试示例

### 创建测试类
在您的 Spring Boot 项目中创建一个简单的测试类：

```java
package com.example.demo.test;

import org.springframework.stereotype.Service;

@Service
public class TestService {
    
    // 将光标放在这里，然后右键
    // 应该能看到 "Injecting a bean in Spring Boot" 选项
    
}
```

### 预期行为
1. 右键后应该看到菜单项 "Injecting a bean in Spring Boot"
2. 点击后应该弹出二级菜单：
   - Field Injection
   - Constructor Injection
3. 点击任一选项应该弹出 Bean 选择对话框
4. 搜索并选择一个 Bean
5. 点击 OK 后应该自动生成注入代码

## 常见问题 FAQ

### Q: 能看到菜单但点击没反应？
**A**: 这可能是因为：
- 当前文件不是有效的 Java 类
- 光标不在类定义中
- 项目中没有找到任何 Spring Bean

### Q: 对话框中没有显示任何 Bean？
**A**: 检查：
- 项目是否是 Spring Boot 项目
- Bean 类是否有正确的注解（@Component, @Service 等）
- 项目是否已完全加载（等待 IDEA 完成索引）

### Q: 注入的代码格式不对？
**A**: 这是正常的，插件会自动调用 IDEA 的代码格式化功能
- 如果不满意，可以手动调整
- 或者修改 `File -> Settings -> Code Style -> Java` 中的配置

## 联系支持

如果以上所有步骤都无法解决问题，请提供以下信息：

1. IDEA 版本号
2. 插件版本（test-demo-1.0-SNAPSHOT）
3. 项目类型（Maven/Gradle）
4. 是否有其他 Spring 相关插件
5. idea.log 中的相关错误信息

## 技术细节

### 插件注册位置
插件在 `plugin.xml` 中注册了以下菜单组：
- `EditorPopupMenu` - 编辑器右键菜单
- `CodeMenu` - 代码主菜单  
- `ProjectViewPopupMenu` - 项目视图右键菜单

### Action 更新逻辑
```java
// 默认可见但禁用
e.getPresentation().setEnabled(false);
e.getPresentation().setVisible(true);

// 只有在 Java 文件中才启用
if (psiFile != null && "JAVA".equals(fileTypeName)) {
    e.getPresentation().setEnabled(true);
    e.getPresentation().setVisible(true);
}
```

这样可以确保菜单项始终可见，但在非 Java 文件中不可点击。
