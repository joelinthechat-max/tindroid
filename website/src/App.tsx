import { useState, type CSSProperties } from "react";
import { ArrowDownRight, ArrowRight, ArrowUpRight, ChevronDown, Fingerprint, KeyRound, LockKeyhole, Menu, MessageCircle, Shield, ShieldCheck, Smartphone, Users, X } from "lucide-react";

const orbitCards = [
  { title: "Private by design", detail: "Privacy comes first", icon: ShieldCheck, tone: "green", angle: "0deg" },
  { title: "Your conversations", detail: "Keep the focus on people", icon: MessageCircle, tone: "lavender", angle: "60deg" },
  { title: "Share with care", detail: "Your files deserve care", icon: KeyRound, tone: "peach", angle: "120deg" },
  { title: "Privacy controls", detail: "Choose what you share", icon: Fingerprint, tone: "blue", angle: "180deg" },
  { title: "Device security", detail: "Your devices, your choice", icon: Smartphone, tone: "pink", angle: "240deg" },
  { title: "Built with purpose", detail: "A safer way to connect", icon: Users, tone: "mint", angle: "300deg" },
];

const features = [
  { icon: LockKeyhole, title: "Privacy at the centre", body: "6PIN is being built around a simple idea: your personal conversations should be treated with care." },
  { icon: Shield, title: "Thoughtful security", body: "We are developing a layered security approach, with clear explanations of what is available and what is still in progress." },
  { icon: Smartphone, title: "Made for everyday messaging", body: "A familiar messaging experience, designed to make staying connected feel simple and intentional." },
];

export default function App() {
  const [menuOpen, setMenuOpen] = useState(false);
  const closeMenu = () => setMenuOpen(false);
  return <main>
    <section className="hero" id="top">
      <header className="nav">
        <a className="brand" href="#top" aria-label="6PIN home">6PIN<span>°</span></a>
        <nav className={menuOpen ? "nav-links open" : "nav-links"} aria-label="Main navigation">
          <a href="#features" onClick={closeMenu}>Features</a><a href="#privacy" onClick={closeMenu}>Privacy</a><a href="#how" onClick={closeMenu}>How it works</a><a href="#faq" onClick={closeMenu}>FAQ</a>
        </nav>
        <a className="nav-cta" href="#features">Discover 6PIN <ArrowUpRight size={14}/></a>
        <button className="menu-toggle" aria-label={menuOpen ? "Close menu" : "Open menu"} onClick={() => setMenuOpen(v => !v)}>{menuOpen ? <X/> : <Menu/>}</button>
      </header>

      <div className="hero-copy">
        <p className="eyebrow"><span className="eyebrow-dot"/> A more considered way to connect</p>
        <h1>Your conversations.<br/><em>Your privacy.</em></h1>
        <p className="hero-sub">A more private way to message the people who matter.<br className="desktop-break"/> Built with privacy at the centre.</p>
        <div className="hero-actions"><a className="button-primary" href="#features">Explore 6PIN <ArrowRight size={16}/></a><a className="button-secondary" href="#privacy"><span className="play-mark"><ArrowDownRight size={13}/></span> How privacy works</a></div>
      </div>

      <div className="orbit-stage" aria-label="Illustration of privacy and messaging features">
        <div className="orbit-halo halo-one"/><div className="orbit-halo halo-two"/>
        <div className="orbit-ring"><div className="orbit-track">{orbitCards.map((item, i) => { const Icon=item.icon; return <div className="orbit-panel" style={{"--angle":item.angle,"--delay":String(i*.12)+"s"} as CSSProperties} key={item.title}><div className="orbit-card"><span className={"mini-icon "+item.tone}><Icon size={17}/></span><strong>{item.title}</strong><small>{item.detail}</small></div></div>})}</div></div>
        <div className="orbit-core"><div className="core-glow"/><div className="core-icon"><LockKeyhole size={46} strokeWidth={1.25}/></div><span className="core-label">6PIN / PRIVATE SPACE</span></div>
        <div className="float-card float-left"><span className="sound-wave"><i/><i/><i/><i/><i/></span><strong>Stay close.<br/>Stay in control.</strong><small>Connection, with intention.</small></div>
        <div className="float-card float-right"><div className="avatar-stack"><span>J</span><span>A</span><span>M</span><b>+</b></div><strong>People first.<br/>Always.</strong><small>Make room for what matters.</small></div>
        <div className="orbit-stamp"><svg viewBox="0 0 100 100" aria-hidden="true"><defs><path id="stamp-circle" d="M50 50m-36 0a36 36 0 1 1 72 0a36 36 0 1 1 -72 0"/></defs><text><textPath href="#stamp-circle">YOUR SPACE • YOUR CHOICE • 6PIN • </textPath></text></svg><span>✳</span></div>
        <div className="orbit-caption caption-left"><span/>Thoughtful by design</div><div className="orbit-caption caption-right">Less noise. More trust.<span/></div>
      </div>
      <a className="scroll-hint" href="#features">Scroll to explore <span><ArrowDownRight size={14}/></span></a>
    </section>

    <section className="feature-section" id="features">
      <div className="section-heading"><p className="eyebrow">A better foundation</p><h2>Messaging should feel<br/><em>personal. And private.</em></h2><p>6PIN brings the essentials together in an experience shaped around people, privacy and care.</p></div>
      <div className="feature-grid">{features.map(({icon:Icon,title,body},i)=><article className="feature-card" key={title}><div className="feature-icon"><Icon size={22}/></div><span className="feature-number">0{i+1}</span><h3>{title}</h3><p>{body}</p><a href="#privacy" aria-label={"Learn about "+title}><ArrowUpRight size={17}/></a></article>)}</div>
    </section>

    <section className="privacy-section" id="privacy"><div className="privacy-orb"><div className="privacy-orb-inner"><LockKeyhole size={48}/></div><span className="privacy-orbit-line"/></div><div className="privacy-copy"><p className="eyebrow">Privacy, without the guesswork</p><h2>Clear about what<br/><em>we’re building.</em></h2><p>We believe privacy promises should be backed by working technology, not just reassuring words. 6PIN’s security architecture is under active development. We’ll explain each protection clearly and only describe a capability as available once it has been implemented and verified.</p><a className="text-link" href="#how">Our approach <ArrowRight size={16}/></a></div></section>

    <section className="how-section" id="how"><p className="eyebrow">The 6PIN approach</p><h2>Built carefully.<br/><em>Made for real life.</em></h2><div className="steps"><article><span>01</span><h3>Start with people</h3><p>Keep communication simple, familiar and centred on the people you choose to connect with.</p></article><article><span>02</span><h3>Design for privacy</h3><p>Make privacy an architectural priority and minimise unnecessary exposure of personal information.</p></article><article><span>03</span><h3>Verify every promise</h3><p>Test security features before presenting them as available. Be open about progress and limitations.</p></article></div></section>

    <section className="faq-section" id="faq"><div><p className="eyebrow">A few answers</p><h2>Good questions<br/><em>deserve clarity.</em></h2></div><div className="faq-list"><details><summary>Is 6PIN available now?<ChevronDown size={18}/></summary><p>6PIN is in development. Availability and release information will be shared here when confirmed.</p></details><details><summary>Does 6PIN already use end-to-end encryption?<ChevronDown size={18}/></summary><p>End-to-end encryption is part of the planned security work. It should not be considered live or available until implementation and verification are complete.</p></details><details><summary>Where can I follow progress?<ChevronDown size={18}/></summary><p>This website will be updated with verified product information as development progresses.</p></details></div></section>
    <footer><a className="brand" href="#top">6PIN<span>°</span></a><p>Your conversations. Your privacy.</p><a href="#top" className="back-top">Back to top <ArrowUpRight size={14}/></a><small>© {new Date().getFullYear()} 6PIN. Built with care.</small></footer>
  </main>;
}
