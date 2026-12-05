/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{js,jsx,ts,tsx}'],
  theme: {
    extend: {
      fontFamily: {
        sans: [
          'Inter',
          'ui-sans-serif',
          'system-ui',
          '-apple-system',
          'BlinkMacSystemFont',
          '"Segoe UI"',
          'Roboto',
          '"Helvetica Neue"',
          'Arial',
          'sans-serif',
        ],
      },
      colors: {
        brand: {
          blue: '#2563EB',
          'blue-hover': '#1D4ED8',
          navy: '#172554',
          soft: '#EFF6FF',
        },
        surface: {
          primary: '#FFFFFF',
          secondary: '#F8FAFC',
          border: '#E2E8F0',
        },
        ink: {
          primary: '#0F172A',
          secondary: '#64748B',
        },
        semantic: {
          success: '#16A34A',
          warning: '#D97706',
          danger: '#DC2626',
        },
      },
      container: {
        center: true,
        padding: '1rem',
      },
      boxShadow: {
        subtle: '0 1px 2px rgba(15, 23, 42, 0.04)',
        card: '0 1px 3px rgba(15, 23, 42, 0.05), 0 1px 2px rgba(15, 23, 42, 0.03)',
        'card-hover': '0 6px 16px rgba(15, 23, 42, 0.06)',
      },
      borderRadius: {
        control: '10px',
        surface: '12px',
        feature: '14px',
      },
    },
  },
  plugins: [],
};
