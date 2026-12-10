using System.Collections;
using System.Runtime.InteropServices;
using UnityEngine;
using UnityEngine.SceneManagement;
public sealed class TorkWebStartupProbe : MonoBehaviour {
#if UNITY_WEBGL && !UNITY_EDITOR
 [DllImport("__Internal")] private static extern void TorkWebFrame(string scene);
#endif
 [RuntimeInitializeOnLoadMethod(RuntimeInitializeLoadType.AfterSceneLoad)]
 static void Install() {
  var go=new GameObject("__TorkWebStartupProbe");
  DontDestroyOnLoad(go);
  go.AddComponent<TorkWebStartupProbe>();
 }
 IEnumerator Start() {
  yield return null;
  yield return new WaitForEndOfFrame();
#if UNITY_WEBGL && !UNITY_EDITOR
  TorkWebFrame(SceneManager.GetActiveScene().name);
#endif
  Destroy(gameObject);
 }
}
