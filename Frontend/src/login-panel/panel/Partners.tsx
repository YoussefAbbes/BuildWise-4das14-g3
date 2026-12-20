import './Partners.css';

export interface Partner {
  name: string;
  /** The company's logo, on a transparent ground (an SVG or a PNG). Without one, its name stands in. */
  logo?: string;
}

/** A fixed row of the companies that build with BuildWise: their logos, all in one grey. */
export function Partners({ partners }: { partners: readonly Partner[] }) {
  return (
    <div className="bw-partners">
      <p>Ils construisent avec BuildWise</p>
      <ul>
        {partners.map(({ name, logo }) => (
          <li key={name}>{logo ? <img src={logo} alt={name} loading="lazy" decoding="async" /> : name}</li>
        ))}
      </ul>
    </div>
  );
}
