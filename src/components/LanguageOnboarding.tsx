import React from 'react';
import { ArrowDown, ArrowUp } from 'lucide-react';
import { LANGUAGE_LABELS, LanguageCode, UserPreferences } from '../types/cinema';

interface LanguageOnboardingProps {
  prefs: UserPreferences;
  onChangePrefs: (patch: Partial<UserPreferences>) => void;
  onFinish: () => void;
}

export const LanguageOnboarding: React.FC<LanguageOnboardingProps> = ({
  prefs,
  onChangePrefs,
  onFinish,
}) => {
  const moveLanguage = (idx: number, delta: -1 | 1) => {
    const next = [...prefs.languageOrder];
    const target = idx + delta;
    if (target < 0 || target >= next.length) return;
    [next[idx], next[target]] = [next[target], next[idx]];
    onChangePrefs({ languageOrder: next });
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-[#0a0a0c] p-6">
      <div className="w-full max-w-xl rounded-xl border border-white/10 bg-[#141418] p-8">
        <p className="text-xs font-medium tracking-wide text-[#e50914]">CinemaHub Content Priority</p>
        <h1 className="mt-2 font-display text-2xl font-bold tracking-tight text-[#f5f5f7]">
          Adjust your preferred content languages
        </h1>
        <p className="mt-1.5 text-sm text-[#b4b4be]">
          The CinemaHub app interface always stays in English. Rank content languages below using your remote.
        </p>

        <div className="mt-6 space-y-2">
          {prefs.languageOrder.map((code: LanguageCode, idx: number) => (
            <div
              key={code}
              className="flex items-center justify-between rounded-lg border border-white/8 bg-[#1a1a20] px-4 py-3"
            >
              <div className="flex items-center gap-3">
                <span className="font-mono text-sm tabular-nums text-[#b4b4be]">{idx + 1}.</span>
                <span className="font-display text-base font-semibold text-[#f5f5f7]">
                  {LANGUAGE_LABELS[code]}
                </span>
              </div>
              <div className="flex items-center gap-1.5">
                <button
                  type="button"
                  disabled={idx === 0}
                  onClick={() => moveLanguage(idx, -1)}
                  aria-label={`Move ${LANGUAGE_LABELS[code]} up`}
                  className="flex h-8 w-8 items-center justify-center rounded-md border border-white/10 text-[#f5f5f7] hover:bg-white/10 disabled:opacity-30"
                >
                  <ArrowUp className="h-4 w-4" />
                </button>
                <button
                  type="button"
                  disabled={idx === prefs.languageOrder.length - 1}
                  onClick={() => moveLanguage(idx, 1)}
                  aria-label={`Move ${LANGUAGE_LABELS[code]} down`}
                  className="flex h-8 w-8 items-center justify-center rounded-md border border-white/10 text-[#f5f5f7] hover:bg-white/10 disabled:opacity-30"
                >
                  <ArrowDown className="h-4 w-4" />
                </button>
              </div>
            </div>
          ))}
        </div>

        <div className="mt-7 flex justify-end">
          <button
            type="button"
            onClick={onFinish}
            className="rounded-lg bg-[#e50914] px-6 py-2.5 text-sm font-semibold text-white hover:bg-[#c80812]"
          >
            Save &amp; Continue
          </button>
        </div>
      </div>
    </div>
  );
};
