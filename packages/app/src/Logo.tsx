const BOW_WING = 'M-3 -3.5 C-8 -6 -15 -11 -19 -11 Q-23 -11 -23 -6 L-23 6 Q-23 11 -19 11 C-15 11 -8 6 -3 3.5 Z';

/** The butler. The Android icons repeat this drawing: res/drawable/ic_launcher_foreground.xml. */
export function Logo({ class: className }: { class?: string }) {
  return (
    <svg class={className} viewBox="0 0 108 108" aria-hidden="true">
      <path fill="#f1c7a5" d="M30 46 C30 30 40 22 54 22 C68 22 78 30 78 46 V54 C78 70 67 80 54 80 C41 80 30 70 30 54 Z" />
      <path fill="#1b1620" d="M28 48 C25 26 38 16 56 16 C74 16 83 28 80 48 C77 40 73 36 68 33 C56 39 42 37 38 36 C33 39 30 43 28 48 Z" />
      <path
        fill="#1b1620"
        transform="translate(-10.8 -16.8) scale(1.2)"
        d="M54 60 C50 56 43 57 40 61 C38 64 34 64 33 61 C32 68 38 71 44 69 C49 68 52 66 54 63 C56 66 59 68 64 69 C70 71 76 68 75 61 C74 64 70 64 68 61 C65 57 58 56 54 60 Z"
      />
      <g fill="#ffffff" transform="translate(54 90) scale(0.85)">
        <path d={BOW_WING} />
        <path d={BOW_WING} transform="scale(-1 1)" />
        <rect x="-5" y="-6" width="10" height="12" rx="3" />
      </g>
    </svg>
  );
}
