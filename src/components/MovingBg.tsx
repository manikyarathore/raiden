/** slow moving background for the welcome screens: two soft glows (the app's orange and blue) drifting
 *  behind a field of grid dots that slides gently. Pure CSS, GPU-friendly, stops for "reduce motion". */
export function MovingBg() {
  return (
    <div className="pointer-events-none fixed inset-0 -z-10 overflow-hidden" aria-hidden>
      <div className="mbg-blob mbg-a" />
      <div className="mbg-blob mbg-b" />
      <div className="mbg-blob mbg-c" />
      <div className="mbg-dots" />
    </div>
  );
}
