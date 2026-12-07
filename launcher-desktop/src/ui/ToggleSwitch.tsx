/* Pill switch: 44×24, accent-tinted with subtle glow when enabled. */

type Props = {
  checked: boolean;
  onChange: (value: boolean) => void;
  disabled?: boolean;
  label?: string;
};

export default function ToggleSwitch({ checked, onChange, disabled = false, label }: Props) {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      aria-label={label}
      disabled={disabled}
      onClick={() => onChange(!checked)}
      className={`relative h-6 w-11 flex-none rounded-full border transition duration-200 ${
        checked
          ? 'border-accent/60 bg-accent shadow-[0_0_14px_-3px_rgba(var(--glow-rgb),0.7)]'
          : 'border-line bg-hover'
      } ${disabled ? 'cursor-default opacity-50' : 'cursor-pointer'}`}
    >
      <span
        className={`absolute left-0.5 top-[1px] h-5 w-5 rounded-full shadow-sm transition-transform duration-200 ${
          checked ? 'translate-x-[20px] bg-canvas ring-1 ring-inset ring-white/25' : 'translate-x-0 bg-white'
        }`}
      />
    </button>
  );
}
