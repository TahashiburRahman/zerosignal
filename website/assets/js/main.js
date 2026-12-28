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
      "No published Android APK release is available yet. Push a version tag (e.g. v1.1.0) to trigger automatic GitHub Release builds.";
    heroMeta.textContent = "No published APK release yet · Coming soon via GitHub Releases";
  }

  function renderRelease(data, apkAsset, sumAsset) {
    const tag = data.tag_name || "Latest";
    const sizeMb = apkAsset.size ? ` (${(apkAsset.size / (1024 * 1024)).toFixed(1)} MB)` : "";
    const preLabel = data.prerelease ? " · Pre-release" : "";

    versionPill.textContent = tag;
    versionPill.style.color = "#00e676";
    releaseNotes.textContent = `Latest published build: ${apkAsset.name}${sizeMb}${preLabel}. Verified directly from GitHub Releases.`;

    apkBtn.href = apkAsset.browser_download_url;
    apkBtn.textContent = `Download ${tag} APK${sizeMb}`;
    apkBtn.classList.remove("disabled");
    apkBtn.removeAttribute("aria-disabled");

    heroBtn.href = apkAsset.browser_download_url;
    heroBtn.textContent = `Download Android APK (${tag})`;
    heroMeta.textContent = `Latest release: ${tag} · ${apkAsset.name}${sizeMb}${preLabel}`;

    if (sumAsset && sumAsset.browser_download_url) {
      checksumBtn.href = sumAsset.browser_download_url;
      checksumBtn.classList.remove("hidden");
    }
  }

  function findAssets(release) {
    const assets = Array.isArray(release.assets) ? release.assets : [];
    return {
      apk: assets.find((a) => typeof a.name === "string" && a.name.toLowerCase().endsWith(".apk")),
      sum: assets.find((a) => typeof a.name === "string" && a.name.toUpperCase().includes("SHA256SUMS")),
    };
  }

  async function loadLatestRelease() {
    try {
      let data = null;
      const latestRes = await fetch(API_URL, { headers: { Accept: "application/vnd.github+json" } });
      if (latestRes.ok) {
        data = await latestRes.json();
      } else {
        // Fallback to /releases in case the latest build was marked as a pre-release
        const listRes = await fetch(`https://api.github.com/repos/${REPO}/releases?per_page=10`, {
          headers: { Accept: "application/vnd.github+json" },
        });
        if (listRes.ok) {
          const list = await listRes.json();
          if (Array.isArray(list)) {
            data = list.find((r) => !r.draft && findAssets(r).apk) || list.find((r) => !r.draft) || null;
          }
        }
      }

      if (!data) {
        setComingSoon();
        return;
      }

      const { apk, sum } = findAssets(data);
      if (!apk || !apk.browser_download_url) {
        setComingSoon(`Release ${data.tag_name || ""} found, waiting for Android APK asset upload from GitHub Actions.`);
        return;
      }

      renderRelease(data, apk, sum);
    } catch {
      setComingSoon("Could not reach GitHub Releases API right now. Please check GitHub Releases directly.");
    }
  }

  loadLatestRelease();
})();
