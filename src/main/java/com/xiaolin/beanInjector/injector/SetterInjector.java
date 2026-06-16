package com.xiaolin.beanInjector.injector;

import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.psi.PsiClass;
import com.intellij.psi.codeStyle.CodeStyleManager;
import com.xiaolin.beanInjector.model.BeanInfo;
import com.xiaolin.beanInjector.util.PsiUtil;

/**
 * Setter 注入器 - 使用 @Autowired 注解生成 setter 方法
 */
public class SetterInjector {

    private static final String AUTOWIRED_ANNOTATION = "org.springframework.beans.factory.annotation.Autowired";

    private SetterInjector() {}

    public static void injectSetter(Project project, Editor editor, PsiClass psiClass, BeanInfo beanInfo) {
        WriteCommandAction.runWriteCommandAction(project, () -> {
            String fieldName = PsiUtil.resolveUniqueFieldName(psiClass, beanInfo.getFieldName(), beanInfo.getQualifiedName());
            if (PsiUtil.fieldExists(psiClass, fieldName)) {
                return;
            }

            Document document = editor.getDocument();
            int classEndOffset = psiClass.getTextRange().getEndOffset();
            String indent = PsiUtil.getLineIndent(document, psiClass.getTextRange().getStartOffset());

            String setterName = "set" + Character.toUpperCase(fieldName.charAt(0)) + fieldName.substring(1);

            StringBuilder methodText = new StringBuilder();
            methodText.append("\n");
            methodText.append(indent).append("@Autowired\n");
            methodText.append(indent).append("public void ").append(setterName)
                      .append("(").append(beanInfo.getSimpleName()).append(" ").append(fieldName).append(") {\n");
            methodText.append(indent).append("    this.").append(fieldName).append(" = ").append(fieldName).append(";\n");
            methodText.append(indent).append("}\n");

            document.insertString(classEndOffset, methodText.toString());

            PsiUtil.addImportIfNecessary(psiClass, beanInfo.getQualifiedName(), project);
            PsiUtil.addImportIfNecessary(psiClass, AUTOWIRED_ANNOTATION, project);

            CodeStyleManager.getInstance(project).reformat(psiClass);
        });
    }
}
