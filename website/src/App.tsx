import OrbitHero from "./components/ui/orbit-cards-hero";
import FeaturesBento from "./components/ui/features-bento";
import PrivacyExperience from "./components/ui/privacy-experience";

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
    </main>
  );
}
