using UnityEditor;
using UnityEditor.Build;
using UnityEditor.Build.Reporting;
public class TorkAndroidBuildSettings : IPreprocessBuildWithReport {
    public int callbackOrder { get { return -1000; } }
    public void OnPreprocessBuild(BuildReport report) {
        if (report.summary.platform != BuildTarget.Android) return;
        PlayerSettings.Android.targetSdkVersion = (AndroidSdkVersions)35;
        PlayerSettings.SetScriptingBackend(BuildTargetGroup.Android, ScriptingImplementation.IL2CPP);
        PlayerSettings.Android.targetArchitectures = AndroidArchitecture.ARM64;
    }
}
