export function Brand({ compact = false }: { compact?: boolean }) {
  return (
    <div className={`brand${compact ? " compact" : ""}`}>
      <img src="/brand/grapple-esl-logo.png" alt="GrappleESL" />
    </div>
  );
}
