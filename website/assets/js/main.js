(() => {
  const REPO = "TahashiburRahman/zerosignal";
  const API_URL = `https://api.github.com/repos/${REPO}/releases/latest`;

  const apkBtn = document.getElementById("android-apk-btn");
  const checksumBtn = document.getElementById("android-checksum-btn");
  const versionPill = document.getElementById("android-version-pill");
  const releaseNotes = document.getElementById("android-release-notes");
  const heroBtn = document.getElementById("hero-download-btn");
  const heroMeta = document.getElementById("hero-release-meta");

  function setComingSoon(reason) {
    versionPill.textContent = "COMING SOON";
    releaseNotes.textContent =
      reason ||
      "No published Android APK release is available yet. Push a version tag (e.g. v1.0.0) to trigger automatic GitHub Release builds.";
    heroMeta.textContent = "No published APK release yet · Coming soon via GitHub Releases";
  }

  async function loadLatestRelease() {
    try {
      const res = await fetch(API_URL, { headers: { Accept: "application/vnd.github+json" } });
      if (!res.ok) {
        setComingSoon();
        return;
      }
      const data = await res.json();
      const assets = Array.isArray(data.assets) ? data.assets : [];
      const apkAsset = assets.find((a) => typeof a.name === "string" && a.name.toLowerCase().endsWith(".apk"));
      const sumAsset = assets.find((a) => typeof a.name === "string" && a.name.toUpperCase().includes("SHA256SUMS"));

      if (!apkAsset || !apkAsset.browser_download_url) {
        setComingSoon(`Release ${data.tag_name || ""} found, waiting for Android APK asset upload.`);
        return;
      }

      const tag = data.tag_name || "Latest";
      const sizeMb = apkAsset.size ? ` (${(apkAsset.size / (1024 * 1024)).toFixed(1)} MB)` : "";

      versionPill.textContent = tag;
      versionPill.style.color = "#00e676";
      releaseNotes.textContent = `Latest published build: ${apkAsset.name}${sizeMb}. Verified directly from GitHub Releases.`;

      apkBtn.href = apkAsset.browser_download_url;
      apkBtn.textContent = `Download ${tag} APK${sizeMb}`;
      apkBtn.classList.remove("disabled");
      apkBtn.removeAttribute("aria-disabled");

      heroBtn.href = apkAsset.browser_download_url;
      heroBtn.textContent = `Download Android APK (${tag})`;
      heroMeta.textContent = `Latest release: ${tag} · ${apkAsset.name}${sizeMb}`;

      if (sumAsset && sumAsset.browser_download_url) {
        checksumBtn.href = sumAsset.browser_download_url;
        checksumBtn.classList.remove("hidden");
      }
    } catch {
      setComingSoon();
    }
  }

  loadLatestRelease();
})();
