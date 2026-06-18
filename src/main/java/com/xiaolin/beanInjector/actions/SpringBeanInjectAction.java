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
import com.xiaolin.beanInjector.injector.ConstructorInjector;
import com.xiaolin.beanInjector.injector.FieldInjector;
import com.xiaolin.beanInjector.model.BeanInfo;
import com.xiaolin.beanInjector.ui.BeanSelectionDialog;
import org.jetbrains.annotations.NotNull;

import java.util.Arrays;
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
            Messages.showWarningDialog("Please place the cursor in a Java class", "Invalid Location");
            return;
        }

        List<String> options = Arrays.asList(
            "Field Injection (Autowired)",
            "Field Injection (Resource)",
            "Constructor Injection (Lombok)",
            "Constructor Injection (generate)"
        );

        JBPopupFactory.getInstance()
            .createListPopup(new BaseListPopupStep<>("Select Injection Type", options) {
                @Override
                public PopupStep<?> onChosen(String selectedValue, boolean finalChoice) {
                    return doFinalStep(() -> {
                        if ("Field Injection (Autowired)".equals(selectedValue)) {
                            showBeanSelectionDialog(InjectionType.FIELD_AUTOWIRED);
                        } else if ("Field Injection (Resource)".equals(selectedValue)) {
                            showBeanSelectionDialog(InjectionType.FIELD_RESOURCE);
                        } else if ("Constructor Injection (Lombok)".equals(selectedValue)) {
                            showBeanSelectionDialog(InjectionType.CONSTRUCTOR_LOMBOK);
                        } else if ("Constructor Injection (generate)".equals(selectedValue)) {
                            showBeanSelectionDialog(InjectionType.CONSTRUCTOR_EXPLICIT);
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
