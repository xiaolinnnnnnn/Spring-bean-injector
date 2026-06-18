package com.xiaolin.beanInjector.actions;

import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.ui.popup.JBPopupFactory;
import com.intellij.openapi.ui.popup.PopupStep;
import com.intellij.openapi.ui.popup.util.BaseListPopupStep;
import com.intellij.openapi.util.Key;
import com.intellij.psi.JavaPsiFacade;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiJavaFile;
import com.intellij.psi.search.GlobalSearchScope;
import com.intellij.psi.util.PsiTreeUtil;
import com.xiaolin.beanInjector.i18n.I18n;
import com.xiaolin.beanInjector.injector.ConstructorInjector;
import com.xiaolin.beanInjector.injector.FieldInjector;
import com.xiaolin.beanInjector.model.BeanInfo;
import com.xiaolin.beanInjector.settings.PluginSettings;
import com.xiaolin.beanInjector.ui.BeanSelectionDialog;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public class SpringBeanInjectAction extends AnAction {

    private PsiClass currentClass;
    private Editor currentEditor;
    private Project currentProject;

    @Override
    public void actionPerformed(@NotNull AnActionEvent e) {
        currentProject = e.getProject();
        currentEditor = e.getData(com.intellij.openapi.actionSystem.CommonDataKeys.EDITOR);
        PsiFile psiFile = e.getData(com.intellij.openapi.actionSystem.CommonDataKeys.PSI_FILE);

        if (currentProject == null || psiFile == null) return;

        currentClass = getClassAtCaret(psiFile, currentEditor);
        if (currentClass == null) {
            Messages.showWarningDialog(I18n.get("action.invalidLocation"), I18n.get("action.invalidLocation"));
            return;
        }

        PluginSettings settings = PluginSettings.getInstance();
        // 构建注入方式选项（从设置中过滤）
        List<String> options = new ArrayList<>();
        List<InjectionType> types = new ArrayList<>();
        if (settings.isFieldAutowiredEnabled()) {
            options.add(I18n.get("popup.fieldAutowired")); types.add(InjectionType.FIELD_AUTOWIRED);
        }
        if (settings.isFieldResourceEnabled()) {
            options.add(I18n.get("popup.fieldResource")); types.add(InjectionType.FIELD_RESOURCE);
        }
        if (settings.isConstructorLombokEnabled()) {
            options.add(I18n.get("popup.constructorLombok")); types.add(InjectionType.CONSTRUCTOR_LOMBOK);
        }
        if (settings.isConstructorExplicitEnabled()) {
            options.add(I18n.get("popup.constructorExplicit")); types.add(InjectionType.CONSTRUCTOR_EXPLICIT);
        }
        // safety net: 全部禁用时使用默认全选
        if (options.isEmpty()) {
            options.add(I18n.get("popup.fieldAutowired")); types.add(InjectionType.FIELD_AUTOWIRED);
            options.add(I18n.get("popup.fieldResource")); types.add(InjectionType.FIELD_RESOURCE);
            options.add(I18n.get("popup.constructorLombok")); types.add(InjectionType.CONSTRUCTOR_LOMBOK);
            options.add(I18n.get("popup.constructorExplicit")); types.add(InjectionType.CONSTRUCTOR_EXPLICIT);
        }

        JBPopupFactory.getInstance()
            .createListPopup(new BaseListPopupStep<>(I18n.get("popup.selectType"), options) {
                @Override
                public PopupStep<?> onChosen(String selectedValue, boolean finalChoice) {
                    return doFinalStep(() -> {
                        int idx = options.indexOf(selectedValue);
                        if (idx >= 0 && idx < types.size()) {
                            showBeanSelectionDialog(types.get(idx));
                        }
                    });
                }
            })
            .showInBestPositionFor(e.getDataContext());
    }

    @Override
    public void update(@NotNull AnActionEvent e) {
        Project project = e.getProject();
        PsiFile psiFile = e.getData(com.intellij.openapi.actionSystem.CommonDataKeys.PSI_FILE);
        Editor editor = e.getData(com.intellij.openapi.actionSystem.CommonDataKeys.EDITOR);

        e.getPresentation().setText(I18n.get("action.menuText", "Injecting a Bean in Spring"));

        if (project == null || psiFile == null) {
            e.getPresentation().setEnabledAndVisible(false);
            return;
        }

        if (!"JAVA".equals(psiFile.getFileType().getName())) {
            e.getPresentation().setEnabled(false);
            return;
        }

        // 检查光标是否在类内部
        if (editor != null) {
            int offset = editor.getCaretModel().getOffset();
            PsiElement elementAtCaret = psiFile.findElementAt(offset);
            PsiClass containingClass = PsiTreeUtil.getParentOfType(elementAtCaret, PsiClass.class);
            if (containingClass == null) {
                e.getPresentation().setEnabled(false);
                return;
            }
        }

        // 检查项目是否有 Spring 依赖（快速探测 @Component 注解类）
        if (!hasSpringDependency(project)) {
            e.getPresentation().setEnabled(false);
            return;
        }

        e.getPresentation().setEnabled(true);
        e.getPresentation().setVisible(true);
    }

    private static final Key<Boolean> SPRING_DETECTED_KEY = Key.create("SpringBeanInjector.hasSpring");

    private boolean hasSpringDependency(Project project) {
        Boolean cached = project.getUserData(SPRING_DETECTED_KEY);
        if (cached != null) return cached;
        PsiClass componentClass = JavaPsiFacade.getInstance(project)
            .findClass("org.springframework.stereotype.Component", GlobalSearchScope.allScope(project));
        boolean result = componentClass != null;
        project.putUserData(SPRING_DETECTED_KEY, result);
        return result;
    }

    @Override
    public @NotNull ActionUpdateThread getActionUpdateThread() {
        return ActionUpdateThread.BGT;
    }

    private PsiClass getClassAtCaret(PsiFile psiFile, Editor editor) {
        if (editor == null || psiFile == null) return null;
        int offset = editor.getCaretModel().getOffset();
        PsiElement elementAtCaret = psiFile.findElementAt(offset);
        if (elementAtCaret == null) return findFirstClass(psiFile);
        PsiClass containingClass = PsiTreeUtil.getParentOfType(elementAtCaret, PsiClass.class);
        return containingClass != null ? containingClass : findFirstClass(psiFile);
    }

    private PsiClass findFirstClass(PsiFile psiFile) {
        if (psiFile instanceof PsiJavaFile) {
            PsiClass[] classes = ((PsiJavaFile) psiFile).getClasses();
            if (classes.length > 0) return classes[0];
        }
        return null;
    }

    private void showBeanSelectionDialog(InjectionType injectionType) {
        if (currentProject == null || currentClass == null) return;

        BeanSelectionDialog dialog = new BeanSelectionDialog(currentProject);
        dialog.show();

        if (dialog.isOK()) {
            List<BeanInfo> selectedBeans = dialog.getSelectedBeans();
            if (selectedBeans != null && !selectedBeans.isEmpty()) {
                for (BeanInfo selectedBean : selectedBeans) {
                    switch (injectionType) {
                        case FIELD_AUTOWIRED:
                            FieldInjector.injectField(currentProject, currentEditor, currentClass, selectedBean);
                            break;
                        case FIELD_RESOURCE:
                            FieldInjector.injectFieldWithResource(currentProject, currentEditor, currentClass, selectedBean);
                            break;
                        case CONSTRUCTOR_LOMBOK:
                            ConstructorInjector.injectLombok(currentProject, currentEditor, currentClass, selectedBean);
                            break;
                        case CONSTRUCTOR_EXPLICIT:
                            ConstructorInjector.injectExplicitConstructor(currentProject, currentEditor, currentClass, selectedBean);
                            break;
                    }
                }
            }
        }
    }

    private enum InjectionType {
        FIELD_AUTOWIRED,
        FIELD_RESOURCE,
        CONSTRUCTOR_LOMBOK,
        CONSTRUCTOR_EXPLICIT
    }
}
