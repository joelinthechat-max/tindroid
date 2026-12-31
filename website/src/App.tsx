import MobileResponsive from "./components/ui/mobile-responsive";
import OrbitHero from "./components/ui/orbit-cards-hero";
import FeaturesBento from "./components/ui/features-bento";
import PrivacyExperience from "./components/ui/privacy-experience";
import HowItWorks from "./components/ui/how-it-works";
import TheSixpinExperience from "./components/ui/the-sixpin-experience";
import SecurityArchitecture from "./components/ui/security-architecture";
import PrivacyCommitments from "./components/ui/privacy-commitments";
import FaqSection from "./components/ui/faq-section";
import BrandStory from "./components/ui/brand-story";
import ClosingCtaFooter from "./components/ui/closing-cta-footer";

export default function App() {
  return (
    <main>
      <OrbitHero
        brand="6PIN"
        titleLine1="Your conversations."
        titleLine2="deserve privacy."
        subtitle={"A more private way to message the people who matter,\nwith privacy at the centre."}
        primaryCta="Explore 6PIN"
        secondaryCta="Our approach"
        ringSeconds={46}
      />
      <FeaturesBento />
      <PrivacyExperience />
      <HowItWorks />
      <TheSixpinExperience />
      <SecurityArchitecture />
      <PrivacyCommitments />
      <FaqSection />
      <BrandStory />
      <ClosingCtaFooter />
      <MobileResponsive />
    </main>
  );
}
