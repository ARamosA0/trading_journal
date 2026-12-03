import { useEffect, useRef, useState } from 'react';

type SupportPopoverProps = {
  collapsed: boolean;
};

function SupportPopover({ collapsed }: SupportPopoverProps) {
  const [isOpen, setIsOpen] = useState(false);
  const rootRef = useRef<HTMLDivElement>(null);
  const triggerRef = useRef<HTMLButtonElement>(null);

  useEffect(() => {
    if (!isOpen) return;

    const closeOnOutsideClick = (event: PointerEvent) => {
      if (!rootRef.current?.contains(event.target as Node)) setIsOpen(false);
    };
    const closeOnEscape = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setIsOpen(false);
        triggerRef.current?.focus();
      }
    };

    document.addEventListener('pointerdown', closeOnOutsideClick);
    document.addEventListener('keydown', closeOnEscape);
    return () => {
      document.removeEventListener('pointerdown', closeOnOutsideClick);
      document.removeEventListener('keydown', closeOnEscape);
    };
  }, [isOpen]);

  return (
    <div ref={rootRef} className="relative">
      <button
        ref={triggerRef}
        type="button"
        aria-expanded={isOpen}
        aria-controls="support-popover"
        title={collapsed ? 'Support' : undefined}
        onClick={() => setIsOpen((open) => !open)}
        className={`flex w-full items-center gap-3 rounded-lg border-l-2 p-3 text-sm transition ${isOpen ? 'border-[var(--accent)] bg-[var(--accent-dim)] text-[var(--text)]' : 'border-transparent text-[var(--text2)] hover:bg-[var(--bg3)] hover:text-[var(--text)]'}`}
      >
        <span className="inline-flex h-6 w-6 flex-shrink-0 items-center justify-center">
          <svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
            <path d="M20.8 8.7c0 5.4-8.8 11-8.8 11s-8.8-5.6-8.8-11a4.7 4.7 0 0 1 8.8-2.2 4.7 4.7 0 0 1 8.8 2.2Z" />
          </svg>
        </span>
        <span className={collapsed ? 'md:hidden' : ''}>Support</span>
      </button>

      {isOpen && (
        <section
          id="support-popover"
          aria-labelledby="support-popover-title"
          className="fixed inset-x-4 bottom-4 z-[60] max-h-[min(80vh,28rem)] overflow-y-auto rounded-xl border border-[var(--border2)] bg-[var(--surface)] p-5 shadow-2xl md:absolute md:bottom-0 md:left-full md:right-auto md:ml-3 md:w-80"
        >
          <div className="flex items-start justify-between gap-4">
            <div>
              <p className="text-[10px] font-semibold uppercase tracking-[0.2em] text-[var(--accent)]">Community supported</p>
              <h2 id="support-popover-title" className="mt-2 text-lg font-semibold text-[var(--text)]">Support TradeVault</h2>
              <p className="mt-1 text-sm text-[var(--text3)]">Your support helps us keep improving the journal.</p>
            </div>
            <button
              type="button"
              aria-label="Close Support panel"
              onClick={() => {
                setIsOpen(false);
                triggerRef.current?.focus();
              }}
              className="rounded-md px-2 text-xl leading-6 text-[var(--text3)] hover:bg-[var(--bg3)] hover:text-[var(--text)]"
            >
              ×
            </button>
          </div>

          <div className="mt-5 space-y-3">
            <button
              type="button"
              disabled
              className="flex w-full items-center justify-between gap-3 rounded-lg border border-[var(--border2)] bg-[var(--bg3)] p-3 text-left opacity-70"
            >
              <span>
                <span className="block text-sm font-semibold text-[var(--text)]">Buy Me a Coffee</span>
                <span className="mt-1 block text-xs text-[var(--text3)]">Donation profile link needed</span>
              </span>
              <span aria-hidden="true" className="text-lg text-[var(--gold)]">☕</span>
            </button>

            <button
              type="button"
              disabled
              className="flex w-full items-center justify-between gap-3 rounded-lg border border-[var(--border2)] bg-[var(--bg3)] p-3 text-left opacity-70"
            >
              <span>
                <span className="block text-sm font-semibold text-[var(--text)]">Crypto via Bitget</span>
                <span className="mt-1 block text-xs text-[var(--text3)]">Coin, network, and address needed</span>
              </span>
              <span aria-hidden="true" className="text-lg text-[var(--accent)]">₿</span>
            </button>
          </div>
        </section>
      )}
    </div>
  );
}

export default SupportPopover;
