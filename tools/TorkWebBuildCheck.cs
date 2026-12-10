using System;
using System.Collections.Generic;
using System.IO;
using UnityEditor;
using UnityEditor.Build;
using UnityEditor.Build.Reporting;
using UnityEditor.SceneManagement;
using UnityEngine;

// Fail rather than substitute fake gameplay. Do not modify materials.
public sealed class TorkWebBuildCheck : IPreprocessBuildWithReport {
 public int callbackOrder { get { return -1000; } }
 public void OnPreprocessBuild(BuildReport report) {
  if(report.summary.platform != BuildTarget.WebGL) return;
  PlayerSettings.WebGL.compressionFormat = WebGLCompressionFormat.Disabled;
  int enabled=0, missing=0; var issues=new List<string>();
  var original=EditorSceneManager.GetSceneManagerSetup();
  try {
   foreach(var item in EditorBuildSettings.scenes) {
    if(!item.enabled) continue;
    enabled++;
    if(!File.Exists(item.path)) {issues.Add("Missing scene: "+item.path);continue;}
    var scene=EditorSceneManager.OpenScene(item.path,OpenSceneMode.Single);
    foreach(var go in scene.GetRootGameObjects())
     foreach(var t in go.GetComponentsInChildren<Transform>(true)) {
      int n=GameObjectUtility.GetMonoBehavioursWithMissingScriptCount(t.gameObject);
      if(n>0) {missing+=n;if(issues.Count<100)issues.Add(item.path+" : "+t.name+" missing scripts "+n);}
     }
   }
  } finally {if(original.Length>0) EditorSceneManager.RestoreSceneManagerSetup(original);}
  if(enabled==0) throw new BuildFailedException("No enabled original build scenes. Restore original scene order.");
  if(issues.Count>0) throw new BuildFailedException("Scene/script audit failed ("+missing+" missing scripts): "+String.Join("\n",issues.ToArray()));
  Debug.Log("TORK_WEB_AUDIT: "+enabled+" enabled scenes; no missing MonoBehaviour references detected in these scenes.");
 }
}
