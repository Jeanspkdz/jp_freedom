const REACTIONS = Object.freeze({ wave: 1400, launch: 1200, celebrate: 2200, acknowledge: 1100, wake: 1500 });

/** SVG puppet. No script in the SVG, no remote assets, no timers in hidden tabs. */
export async function mountTallyMascot(host, { mood = 'curious', fetchRef = globalThis.fetch } = {}) {
  if (!host) return null;
  const documentRef = host.ownerDocument;
  const response = await fetchRef(new URL('../illustrations/tally-comet.svg', import.meta.url));
  if (!response.ok) throw new Error('Tally artwork could not be loaded');
  const parsed = new DOMParser().parseFromString(await response.text(), 'image/svg+xml');
  if (parsed.querySelector('parsererror')) throw new Error('Invalid Tally SVG');
  const svg = documentRef.importNode(parsed.documentElement, true);
  svg.removeAttribute('role');
  svg.setAttribute('aria-hidden', 'true');
  svg.style.width = '100%';
  svg.style.height = '100%';
  svg.style.display = 'block';
  svg.dataset.mood = mood;
  host.replaceChildren(svg);
  let onScreen = true;
  let remaining = 0;
  let started = 0;
  let timer = null;
  let destroyed = false;
  const view = documentRef.defaultView;
  const clear = () => { if (timer !== null) view.clearTimeout(timer); timer = null; };
  const finish = () => { clear(); remaining = 0; delete svg.dataset.reaction; };
  const sync = () => {
    const paused = documentRef.hidden || !onScreen;
    const wasPaused = svg.dataset.paused === 'true';
    svg.dataset.paused = String(paused);
    if (paused && timer !== null) { remaining = Math.max(0, remaining - (performance.now() - started)); clear(); }
    if (!paused && remaining > 0 && (timer === null || wasPaused)) {
      started = performance.now();
      timer = view.setTimeout(finish, remaining);
    }
  };
  const observer = view.IntersectionObserver ? new view.IntersectionObserver(entries => {
    onScreen = entries[0]?.isIntersecting ?? true;
    sync();
  }) : null;
  observer?.observe(host);
  documentRef.addEventListener('visibilitychange', sync);
  const react = (reaction) => {
    if (destroyed || remaining > 0 || !REACTIONS[reaction]) return false;
    svg.dataset.reaction = reaction;
    remaining = REACTIONS[reaction];
    sync();
    return true;
  };
  const greet = () => { if (svg.dataset.mood !== 'sleeping') react('wave'); };
  host.addEventListener('click', greet);
  sync();
  return {
    setMood(value) { svg.dataset.mood = value; },
    react,
    destroy() { destroyed = true; finish(); observer?.disconnect(); documentRef.removeEventListener('visibilitychange', sync); host.removeEventListener('click', greet); },
  };
}
