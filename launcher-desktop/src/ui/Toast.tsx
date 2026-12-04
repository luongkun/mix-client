import { AlertCircle, CheckCircle2, LoaderCircle, Sparkles, X } from 'lucide-react';

type Props = {
  open: boolean;
  tone: string;
  text: string;
  onDismiss: () => void;
};

export default function Toast({ open, tone, text, onDismiss }: Props) {
  if (!open || !text) return null;
  const isError = tone === 'error';
  const isBusy = tone === 'busy';
  const isOk = tone === 'ok';
  const Icon = isError ? AlertCircle : isBusy ? LoaderCircle : isOk ? CheckCircle2 : Sparkles;

  return (
    <div className="pointer-events-none fixed bottom-5 right-6 z-50 flex max-w-sm justify-end">
      <div
        className={`toast-in pointer-events-auto flex items-center gap-2.5 rounded-xl border bg-surface px-3.5 py-2.5 text-[12px] shadow-[0_18px_40px_-14px_rgba(0,0,0,0.9)] ${
          isError
            ? 'border-rose-400/35 text-rose-100'
            : isOk
              ? 'border-accent/35 text-ink'
              : 'border-line text-ink-2'
        }`}
      >
        <Icon
          size={15}
          aria-hidden="true"
          className={`flex-none ${
            isError
              ? 'text-rose-300'
              : isBusy
                ? 'animate-spin text-accent motion-reduce:animate-none'
                : 'text-accent'
          }`}
        />
        <span className="min-w-0 flex-1 break-words leading-snug">{text}</span>
        <button
          type="button"
          onClick={onDismiss}
          aria-label="Dismiss notification"
          className="grid h-6 w-6 flex-none place-items-center rounded-md text-ink-3 transition hover:bg-hover hover:text-ink"
        >
          <X size={13} aria-hidden="true" />
        </button>
      </div>
    </div>
  );
}
