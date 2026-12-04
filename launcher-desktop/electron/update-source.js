import { validateDownloadUrl } from './downloads.js';

export const DEFAULT_UPDATE_URL = 'https://github.com/luongkun/mix-client/releases/latest/download/update.json';

/** An offline Gradle build still ships updates. Disabling the feed is explicit. */
export function releaseUpdateSource({ url, disabled = false } = {}) {
  if (disabled) return { updateUrl: '', disabled: true };
  const updateUrl = String(url ?? '').trim() || DEFAULT_UPDATE_URL;
  validateDownloadUrl(updateUrl);
  return { updateUrl, disabled: false };
}
