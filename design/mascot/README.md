# Tally, the comet companion

The supplied model sheet is the character reference: a curious lavender comet,
cream luminous core, curved trailing lobes, small flippers, and a four-point forehead
star. The vector adaptation uses the sheet's cream, gold, lavender and purple palette.

Open `preview.html` to inspect expressions, swimming, acceleration, greetings and
celebration. `cosmic-swimmer.svg` is the self-contained transparent SVG; its production
copy is `apps/chrome-extension/illustrations/tally-comet.svg`. Both must stay identical.
SVG has no raster layers, external dependencies or embedded script.

## Behavior

- Session completion: a 2.2 second celebration, then a happy pose. A saved review gets
  a brief acknowledgment, or another celebration when the linked task was completed.
- Rest offer: a relaxed pose. Active rest: closed eyes, cloud, slow breathing and sleep
  marks. Accidental touches do not wake a sleeping companion.
- Android block: focused, or thoughtful when the website filter requires setup.
- Chrome block: focused while a session exists, otherwise curious. The foreground
  companion remains present with either background. Keyboard and pointer activation
  both greet it. The terrain scene uses the character only behind the blocked page.

Touch produces a 1.4 second greeting without interrupting an achievement. Native
stable event IDs are stored in a bounded local history, preventing replay when a
screen is reopened or recreated. There are no angry or punitive reactions.

The companion appears only on blocked-app/site screens, completed-session review,
the rest offer and active rest. Home, session setup/confirmation, the running timer,
tasks, daily review and settings do not display it.

## Rendering and accessibility

Android's `mascot` feature exposes `TallyMascot`, `MascotMood` and `MascotReaction`.
Its Compose Canvas draws vector parts directly; no WebView, bitmap swapping or new
runtime dependency is used. Tail lobes deform at offset phases, flippers paddle in
opposition, and the face blinks independently. A single animation clock stops when
the component is outside the visible viewport or its activity is not resumed.

Chrome mounts the same vector design as inline SVG through `mountTallyMascot`.
IntersectionObserver and document visibility pause animations and finite reactions.
The SVG image fallback preserves the character if mounting fails. Android Remove
animations and web prefers-reduced-motion suppress spatial animation while keeping
the current pose and brief expressive feedback. The companion is keyboard accessible
on web and has a named action and state description on Android.

## Verification

- Android unit tests cover saving and restoring consumed event IDs.
- Android instrumentation covers expressions, reduced-motion greetings, sleep and
  screen reentry without repeating achievements. Placement tests verify absence from
  the dashboard, session preparation,
  confirmation, running timer and daily review, as well as presence in the four
  allowed situations. Existing session instrumentation checks controls remain usable.
- Run `pnpm --dir apps/chrome-extension test` for extension regression tests.
- Run `pnpm --dir apps/chrome-extension test:mascot-browser` with Chrome for Testing
  installed, or CHROME_PATH set. This uses a temporary unpacked-extension profile to
  verify CSP, independent flipper movement, keyboard greeting, focused state from a
  real stored session, both backgrounds, offscreen pause and reduced motion.
