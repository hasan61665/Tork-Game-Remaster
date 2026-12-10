mergeInto(LibraryManager.library, {
 TorkWebFrame: function(scene) {
   window.__torkStartup = { scene: UTF8ToString(scene), frameReached: true };
 }
});
