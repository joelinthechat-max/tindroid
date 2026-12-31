import { ArrowUpRight, Compass, Code2, ShieldCheck } from "lucide-react";

const disciplines = [
  {
    number: "01",
    icon: Compass,
    title: "Product thinking",
    detail: "A clear point of view about identity, privacy and everyday communication.",
  },
  {
    number: "02",
    icon: Code2,
    title: "Engineering",
    detail: "Turning the product direction into a dependable, thoughtful experience.",
  },
  {
    number: "03",
    icon: ShieldCheck,
    title: "Privacy architecture",
    detail: "Treating data protection and user control as design requirements.",
  },
];

const css = `
.brand-story{position:relative;isolation:isolate;overflow:hidden;padding:clamp(88px,10vw,138px) max(7vw,24px);background:#f4f2ec;color:#171b21}
.brand-story:before{content:"";position:absolute;z-index:-1;left:-210px;top:90px;width:460px;height:460px;border:1px solid #d9e0e7;border-radius:50%;box-shadow:0 0 0 38px #e4e8e91a,0 0 0 90px #e4e8e91a}
.brand-story-shell{max-width:1120px;margin:auto}
.brand-story-head{max-width:710px;margin:0 auto 54px;text-align:center}
.brand-story-kicker{display:inline-flex;align-items:center;gap:9px;color:#60758e;font:700 9px "DM Sans",sans-serif;letter-spacing:.17em;text-transform:uppercase}
.brand-story-kicker i{width:6px;height:6px;border-radius:50%;background:#2d8be8;box-shadow:0 0 0 5px #dceafa}
.brand-story-head h2{margin:21px 0 17px;font:500 clamp(48px,6vw,76px)/.94 "Newsreader",Georgia,serif;letter-spacing:-.065em}
.brand-story-head h2 em{color:#287fcf;font-weight:400}
.brand-story-head p{max-width:540px;margin:auto;color:#777f88;font:400 12px/1.9 "DM Sans",sans-serif}
.brand-story-grid{display:grid;grid-template-columns:.82fr 1.18fr;gap:18px;align-items:stretch}
.brand-lead-card{position:relative;display:flex;flex-direction:column;justify-content:space-between;min-height:390px;overflow:hidden;padding:31px;border-radius:25px;background:radial-gradient(circle at 80% 6%,#164a83 0,transparent 42%),linear-gradient(145deg,#101d32,#07101f);color:#f5f7fb;box-shadow:0 25px 55px -38px #07101f88}
.brand-lead-card:after{content:"";position:absolute;right:-96px;top:76px;width:290px;height:290px;border:1px solid #62a4ec4a;border-radius:50%;box-shadow:0 0 0 28px #62a4ec0d,0 0 0 58px #62a4ec0b}
.brand-lead-top{position:relative;z-index:1;display:flex;align-items:center;justify-content:space-between;color:#9bb4d0;font:700 8px "DM Sans",sans-serif;letter-spacing:.16em;text-transform:uppercase}
.brand-lead-mark{position:relative;z-index:1;display:grid;place-items:center;width:76px;height:76px;border:1px solid #8dbcf044;border-radius:50%;background:linear-gradient(145deg,#1b3b61,#0b1b31);box-shadow:0 0 0 10px #6da6e70a,0 12px 35px #0004;color:#f5f8ff;font:500 31px "Newsreader",Georgia,serif}
.brand-lead-name{position:relative;z-index:1;margin-top:29px}
.brand-lead-name span{display:block;color:#9bb4d0;font:700 8px "DM Sans",sans-serif;letter-spacing:.16em;text-transform:uppercase}
.brand-lead-name h3{margin:10px 0 7px;color:#fff;font:500 42px/.95 "Newsreader",Georgia,serif;letter-spacing:-.05em}
.brand-lead-name p{max-width:270px;margin:0;color:#aab9cb;font:400 11px/1.8 "DM Sans",sans-serif}
.brand-disciplines{display:grid;grid-template-columns:1fr;gap:11px}
.brand-discipline{display:grid;grid-template-columns:42px 1fr 26px;gap:17px;align-items:center;padding:21px 22px;border:1px solid #e6e6e1;border-radius:18px;background:#fbfaf7;transition:transform .28s ease,border-color .28s ease,box-shadow .28s ease}
.brand-discipline:hover{transform:translateX(5px);border-color:#c8dced;box-shadow:0 15px 30px -25px #172f4b66}
.brand-discipline-icon{display:grid;place-items:center;width:40px;height:40px;border-radius:13px;background:#e8f1f8;color:#2679c3}
.brand-discipline h3{margin:0 0 5px;font:650 12px "DM Sans",sans-serif;letter-spacing:-.02em}
.brand-discipline p{margin:0;color:#858b91;font:400 10px/1.7 "DM Sans",sans-serif}
.brand-discipline-number{align-self:start;color:#a8b3bc;font:600 8px "DM Sans",sans-serif}
.jet-card{position:relative;display:grid;grid-template-columns:.72fr 1.28fr;gap:28px;align-items:center;overflow:hidden;margin-top:20px;padding:clamp(28px,4vw,48px);border:1px solid #1d3654;border-radius:25px;background:radial-gradient(circle at 10% 10%,#173e69 0,transparent 40%),linear-gradient(115deg,#0b1728,#06101e);color:#f5f7fa}
.jet-card:after{content:"";position:absolute;right:-110px;bottom:-240px;width:410px;height:410px;border:1px solid #4c8bc54a;border-radius:50%;box-shadow:0 0 0 36px #4c8bc50d,0 0 0 78px #4c8bc50a;pointer-events:none}
.jet-brand{position:relative;z-index:1}
.jet-label{display:block;margin-bottom:12px;color:#92afd0;font:700 8px "DM Sans",sans-serif;letter-spacing:.19em;text-transform:uppercase}
.jet-wordmark{color:#fff;font:600 clamp(62px,8vw,104px)/.8 "DM Sans",sans-serif;letter-spacing:-.09em}
.jet-wordmark span{color:#318ce6}
.jet-parent-copy{position:relative;z-index:1;max-width:520px}
.jet-parent-copy h3{margin:0 0 11px;font:500 clamp(27px,3vw,38px)/1 "Newsreader",Georgia,serif;letter-spacing:-.045em}
.jet-parent-copy p{margin:0;color:#a5b4c5;font:400 11px/1.85 "DM Sans",sans-serif}
.jet-parent-copy a{display:inline-flex;align-items:center;gap:8px;margin-top:18px;color:#c8ddf5;font:600 9px "DM Sans",sans-serif;letter-spacing:.05em}
@media(max-width:760px){.brand-story{padding:83px 21px}.brand-story-head{margin-bottom:34px}.brand-story-head h2{font-size:clamp(46px,12vw,62px)}.brand-story-grid{grid-template-columns:1fr}.brand-lead-card{min-height:320px;padding:25px}.brand-discipline{padding:17px 16px;grid-template-columns:38px 1fr 20px;gap:12px}.brand-discipline-icon{width:36px;height:36px}.jet-card{grid-template-columns:1fr;gap:26px;padding:29px 24px}.jet-wordmark{font-size:74px}}
@media(prefers-reduced-motion:reduce){.brand-discipline{transition:none}}
`;

export default function BrandStory() {
  return (
    <section className="brand-story" id="minds" aria-labelledby="brand-story-title">
      <style>{css}</style>
      <div className="brand-story-shell">
        <header className="brand-story-head">
          <span className="brand-story-kicker"><i /> The people and the thinking</span>
          <h2 id="brand-story-title">Good technology starts with <em>intention.</em></h2>
          <p>
            6PIN is being shaped around a simple idea: the way we communicate should give
            people more control over their identity, conversations and digital space.
          </p>
        </header>

        <div className="brand-story-grid">
          <article className="brand-lead-card">
            <div className="brand-lead-top"><span>Product direction</span><span>6PIN / 001</span></div>
            <div className="brand-lead-mark" aria-hidden="true">J</div>
            <div className="brand-lead-name">
              <span>Project lead</span>
              <h3>Joel</h3>
              <p>Guiding the product vision, priorities and experience behind 6PIN.</p>
            </div>
          </article>

          <div className="brand-disciplines" aria-label="Disciplines guiding the product">
            {disciplines.map((discipline) => {
              const Icon = discipline.icon;
              return (
                <article className="brand-discipline" key={discipline.number}>
                  <span className="brand-discipline-icon"><Icon size={18} strokeWidth={1.7} /></span>
                  <div>
                    <h3>{discipline.title}</h3>
                    <p>{discipline.detail}</p>
                  </div>
                  <span className="brand-discipline-number">{discipline.number}</span>
                </article>
              );
            })}
          </div>
        </div>

        <section className="jet-card" id="jet" aria-labelledby="jet-title">
          <div className="jet-brand">
            <span className="jet-label">Parent company</span>
            <div className="jet-wordmark" id="jet-title">J<span>E</span>T</div>
          </div>
          <div className="jet-parent-copy">
            <h3>6PIN is a product of JET.</h3>
            <p>
              JET is the parent company behind 6PIN. 6PIN is being developed as its
              private-communications product, with a distinct identity and a focus on
              privacy, control and meaningful connection.
            </p>
            <a href="#top">Discover 6PIN <ArrowUpRight size={13} /></a>
          </div>
        </section>
      </div>
    </section>
  );
}
