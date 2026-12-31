import { ArrowRight, ArrowUp, ShieldCheck } from "lucide-react";

const css = `
.cta-wrap{background:#f4f2eb}
.cta{position:relative;isolation:isolate;overflow:hidden;padding:clamp(85px,10vw,130px) 24px;background:#141b16;color:#f2f2e9}
.cta:before,.cta:after{content:"";position:absolute;z-index:-1;border:1px solid #c8d9b516;border-radius:50%;pointer-events:none}
.cta:before{width:760px;height:760px;left:50%;top:-590px;transform:translateX(-50%)}
.cta:after{width:510px;height:510px;left:50%;top:-465px;transform:translateX(-50%);border-style:dashed}
.cta-glow{position:absolute;z-index:-1;width:480px;height:280px;left:50%;top:0;transform:translateX(-50%);border-radius:50%;background:#a5c67b13;filter:blur(95px)}
.cta-shell{position:relative;z-index:1;max-width:940px;margin:auto;text-align:center}
.cta-kicker{display:inline-flex;align-items:center;gap:9px;color:#adbc9c;font:600 9px "DM Sans",sans-serif;letter-spacing:.17em;text-transform:uppercase}
.cta-kicker i{width:6px;height:6px;border-radius:50%;background:#b8d18b;box-shadow:0 0 10px #b8d18b}
.cta h2{margin:23px 0 17px;color:#f4f2eb;font:500 clamp(50px,7vw,88px)/.91 "Newsreader",Georgia,serif;letter-spacing:-.065em}
.cta h2 em{color:#b8ca9d;font-weight:400}
.cta-copy{max-width:510px;margin:0 auto;color:#a5aea0;font:400 12px/1.9 "DM Sans",sans-serif}
.cta-actions{display:flex;justify-content:center;align-items:center;flex-wrap:wrap;gap:11px;margin-top:29px}
.cta-button{display:inline-flex;align-items:center;justify-content:center;gap:10px;min-height:46px;padding:0 19px;border:1px solid #ffffff20;border-radius:30px;background:#f5f4ed;color:#1b211b;font:600 11px "DM Sans",sans-serif;transition:transform .25s,box-shadow .25s,background .25s}
.cta-button:hover{transform:translateY(-3px);box-shadow:0 12px 26px #0003}
.cta-button.secondary{border-color:#ffffff28;background:#ffffff08;color:#e9ece3}
.cta-button.secondary:hover{background:#ffffff13}
.cta-note{display:flex;justify-content:center;align-items:center;gap:8px;margin:25px 0 0;color:#7f8b7c;font:500 8px "DM Sans",sans-serif;letter-spacing:.08em}
.cta-note svg{color:#b6c995}
.brand-reveal{position:relative;overflow:hidden;padding:clamp(18px,3vw,38px);background:#030a18}.brand-reveal-frame{max-width:1500px;margin:auto;overflow:hidden;border:1px solid #5c86b638;border-radius:18px;box-shadow:0 25px 80px -45px #1d73c8aa}.brand-reveal img{display:block;width:100%;height:auto;animation:brand-reveal-in 1.4s cubic-bezier(.2,.7,.25,1) both}@keyframes brand-reveal-in{from{opacity:.25;transform:scale(1.035)}to{opacity:1;transform:scale(1)}}\n.site-footer{padding:48px 24px 25px;background:#0d110e;color:#efefe7}
.footer-shell{max-width:1180px;margin:auto}
.footer-top{display:grid;grid-template-columns:1.3fr repeat(3,minmax(120px,.7fr));gap:35px;padding-bottom:38px;border-bottom:1px solid #ffffff16}
.footer-brand{display:inline-flex;align-items:center;gap:7px;color:#f3f3ec;font:700 24px "DM Sans",sans-serif;letter-spacing:-1.5px}
.footer-brand img{display:block;width:150px;max-width:100%;height:auto}
.footer-brand-copy{max-width:255px;margin:14px 0 0;color:#879084;font:400 10px/1.8 "DM Sans",sans-serif}
.footer-col{display:flex;flex-direction:column;align-items:flex-start;gap:12px}
.footer-col h3{margin:3px 0 5px;color:#a7b49c;font:600 8px "DM Sans",sans-serif;letter-spacing:.15em;text-transform:uppercase}
.footer-col a{color:#c2c8bc;font:400 10px "DM Sans",sans-serif;transition:color .2s}
.footer-col a:hover{color:#e0f2c4}
.footer-bottom{display:flex;justify-content:space-between;align-items:center;gap:20px;padding-top:21px;color:#778174;font:400 8px "DM Sans",sans-serif}
.footer-back{display:inline-flex;align-items:center;gap:7px;color:#aab5a2;font:500 8px "DM Sans",sans-serif}
@media(max-width:800px){.footer-top{grid-template-columns:1.2fr 1fr 1fr;gap:25px}.footer-brand-block{grid-column:1/-1}.footer-brand-copy{max-width:420px}.footer-col:last-child{grid-column:2}}
@media(max-width:540px){.cta{padding:80px 20px}.cta h2{font-size:clamp(46px,13vw,62px)}.cta-copy{font-size:10px}.cta-button{min-height:43px;padding:0 15px;font-size:10px}.site-footer{padding:36px 20px 20px}.footer-top{grid-template-columns:1fr 1fr;gap:28px 18px}.footer-brand-block{grid-column:1/-1}.footer-col:last-child{grid-column:auto}.footer-bottom{align-items:flex-start;flex-direction:column;gap:13px}}
@media(prefers-reduced-motion:reduce){.cta-button{transition:none}.brand-reveal img{animation:none}}
`;

export default function ClosingCtaFooter() {
  return (
    <div className="cta-wrap" id="about-sixpin">
      <section className="cta" id="get-started" aria-labelledby="cta-title">
        <style>{css}</style>
        <div className="cta-glow" />
        <div className="cta-shell">
          <div className="cta-kicker"><i /> A more considered way to connect</div>
          <h2 id="cta-title">Your next conversation.<br /><em>With more care.</em></h2>
          <p className="cta-copy">
            6PIN is being built around a simple belief: staying close to people should
            feel natural, and privacy should be part of the experience from the start.
          </p>
          <div className="cta-actions">
            <a className="cta-button" href="#features">Explore 6PIN <ArrowRight size={14} /></a>
            <a className="cta-button secondary" href="#privacy-commitments">Our commitments <ShieldCheck size={14} /></a>
          </div>
          <p className="cta-note"><ShieldCheck size={13} /> 6PIN is in development. Public availability will be announced here.</p>
        </div>
      </section>

      <section className="brand-reveal" aria-label="6PIN brand reveal">
        <div className="brand-reveal-frame">
          <img src="/6pin-final-logo-reveal.webp" alt="6PIN — Your conversations. Your privacy. A new way to connect." loading="lazy" />
        </div>
      </section>

      <footer className="site-footer">
        <div className="footer-shell">
          <div className="footer-top">
            <div className="footer-brand-block">
              <a className="footer-brand" href="#top" aria-label="6PIN home"><img src="/6pin-wordmark.webp" alt="6PIN" /></a>
              <p className="footer-brand-copy">
                Your identity. Your conversations. Your control. 6PIN is a product of JET,
                being built around a more private way to stay connected.
              </p>
            </div>
            <nav className="footer-col" aria-label="Explore">
              <h3>Explore</h3>
              <a href="#features">Features</a>
              <a href="#how-it-works">How it works</a>
              <a href="#experience">The experience</a>
              <a href="#faq">FAQ</a>
            </nav>
            <nav className="footer-col" aria-label="Privacy">
              <h3>Privacy</h3>
              <a href="#privacy">Privacy experience</a>
              <a href="#privacy-commitments">Our commitments</a>
              <a href="#security-architecture">Security architecture</a>
            </nav>
            <nav className="footer-col" aria-label="About 6PIN">
              <h3>6PIN</h3>
              <a href="#about-sixpin">About 6PIN</a>
              <a href="#minds">The minds behind 6PIN</a>
              <a href="#jet">Parent company: JET</a>
              <a href="#get-started">Get started</a>
            </nav>
          </div>
          <div className="footer-bottom">
            <span>© 2026 6PIN, a product of JET. All rights reserved.</span>
            <a className="footer-back" href="#top">Back to top <ArrowUp size={12} /></a>
          </div>
        </div>
      </footer>
    </div>
  );
}
