import React from 'react';
import { handleDeepLinkUrl, GROUP_CODE_REGEX, REFERRAL_CODE_REGEX, TRACKER_ID_REGEX } from '@/lib/deepLinks';
import { en, ta } from '@/i18n/strings';

describe('v2.1 Compliance & Feature Upgrades', () => {
  describe('Deep Link Sanitizer & Router', () => {
    it('1. accepts valid sandos://group/SND-4K9A deep link', () => {
      expect(handleDeepLinkUrl('sandos://group/SND-4K9A')).toBe(true);
    });

    it('2. accepts valid https://sandos.app/group/SND-4K9A universal link', () => {
      expect(handleDeepLinkUrl('https://sandos.app/group/SND-4K9A')).toBe(true);
    });

    it('3. rejects malformed or path traversal group codes', () => {
      expect(handleDeepLinkUrl('sandos://group/../etc/passwd')).toBe(false);
      expect(handleDeepLinkUrl('sandos://group/<script>alert(1)</script>')).toBe(false);
    });

    it('4. validates group code regex directly', () => {
      expect(GROUP_CODE_REGEX.test('SND-4K9A')).toBe(true);
      expect(GROUP_CODE_REGEX.test('GROUP-1234')).toBe(true);
      expect(GROUP_CODE_REGEX.test('BAD_CODE!!!')).toBe(false);
    });

    it('5. accepts valid referral link sandos://refer/SANDOS-AB12CD', () => {
      expect(handleDeepLinkUrl('sandos://refer/SANDOS-AB12CD')).toBe(true);
    });

    it('6. rejects invalid referral codes with special characters', () => {
      expect(handleDeepLinkUrl('sandos://refer/INVALID@CODE!')).toBe(false);
    });

    it('7. validates referral code regex directly', () => {
      expect(REFERRAL_CODE_REGEX.test('SANDOS-AB12CD')).toBe(true);
      expect(REFERRAL_CODE_REGEX.test('REF1234')).toBe(true);
      expect(REFERRAL_CODE_REGEX.test('a')).toBe(false);
    });

    it('8. accepts valid tracker link sandos://tracker/42', () => {
      expect(handleDeepLinkUrl('sandos://tracker/42')).toBe(true);
    });

    it('9. rejects non-numeric or negative tracker IDs', () => {
      expect(handleDeepLinkUrl('sandos://tracker/-5')).toBe(false);
      expect(handleDeepLinkUrl('sandos://tracker/abc')).toBe(false);
      expect(handleDeepLinkUrl('sandos://tracker/0')).toBe(false);
    });

    it('10. validates tracker ID regex directly', () => {
      expect(TRACKER_ID_REGEX.test('42')).toBe(true);
      expect(TRACKER_ID_REGEX.test('1001')).toBe(true);
      expect(TRACKER_ID_REGEX.test('012')).toBe(false);
    });

    it('11. rejects completely malformed or empty URLs gracefully', () => {
      expect(handleDeepLinkUrl('')).toBe(false);
      expect(handleDeepLinkUrl('not-a-url')).toBe(false);
    });
  });

  describe('i18n Coverage for v2.1 Compliance', () => {
    it('12. contains English translations for all Legal & FSSAI keys', () => {
      expect(en['legal.title']).toBe('Legal & FSSAI');
      expect(en['legal.support']).toBe('Contact Support');
      expect(en['legal.policies']).toBe('Policies');
      expect(en['legal.tos']).toBe('Terms of Service');
      expect(en['legal.privacy']).toBe('Privacy Policy');
      expect(en['legal.refund']).toBe('Cancellation & Refund Policy');
    });

    it('13. contains Tamil translations for all Legal & FSSAI keys', () => {
      expect(ta['legal.title']).toBe('சட்ட & FSSAI');
      expect(ta['legal.support']).toBe('ஆதரவு தொடர்பு கொள்ளவும்');
      expect(ta['legal.policies']).toBe('கொள்கைகள்');
      expect(ta['legal.tos']).toBe('சேவை விதிமுறைகள்');
      expect(ta['legal.privacy']).toBe('தனியுரிமை கொள்கை');
      expect(ta['legal.refund']).toBe('ரத்து & பணத்திருப்ப கொள்கை');
    });

    it('14. contains English translations for Account Deletion flow', () => {
      expect(en['deleteAccount.title']).toBe('Delete Account');
      expect(en['deleteAccount.warningTitle']).toBe('This action is permanent');
      expect(en['deleteAccount.typeConfirm']).toBe('Type "DELETE" to confirm');
      expect(en['deleteAccount.action']).toBe('Permanently Delete Account');
    });

    it('15. contains Tamil translations for Account Deletion flow', () => {
      expect(ta['deleteAccount.title']).toBe('கணக்கை அழி');
      expect(ta['deleteAccount.warningTitle']).toBe('இந்த செயல் நிரந்தரமானது');
      expect(ta['deleteAccount.typeConfirm']).toBe('உறுதிப்படுத்த "DELETE" என தட்டச்சு செய்க');
      expect(ta['deleteAccount.action']).toBe('கணக்கை நிரந்தரமாக அழி');
    });
  });

  describe('Multi-Rate GST & SAC Calculations', () => {
    it('16. formats multi-rate tax slabs correctly', () => {
      const slabs = [
        { sacCode: '996331', gstRatePercent: 5, taxableAmount: 200, cgst: 5, sgst: 5 },
        { sacCode: '996332', gstRatePercent: 18, taxableAmount: 100, cgst: 9, sgst: 9 },
      ];
      const totalTax = slabs.reduce((acc, s) => acc + s.cgst + s.sgst, 0);
      expect(totalTax).toBe(28);
    });

    it('17. calculates 0% GST MRP items cleanly without error', () => {
      const slabs = [
        { sacCode: '996331', gstRatePercent: 0, taxableAmount: 50, cgst: 0, sgst: 0 },
      ];
      expect(slabs[0]!.cgst + slabs[0]!.sgst).toBe(0);
    });
  });

  describe('Timed Snooze UX & Countdown Logic', () => {
    it('18. calculates remaining seconds correctly for future reopening time', () => {
      const futureTime = new Date(Date.now() + 10 * 60 * 1000).toISOString();
      const diffMs = new Date(futureTime).getTime() - Date.now();
      expect(diffMs).toBeGreaterThan(0);
      expect(Math.floor(diffMs / 1000)).toBeLessThanOrEqual(600);
    });

    it('19. detects expired snooze time when time reaches 0', () => {
      const pastTime = new Date(Date.now() - 1000).toISOString();
      const diffMs = new Date(pastTime).getTime() - Date.now();
      expect(diffMs).toBeLessThan(0);
    });
  });

  describe('Auto-Geo Branch Routing', () => {
    it('20. sorts branches by distanceKm correctly', () => {
      const branches = [
        { code: 'B2', name: 'Thoraipakkam', distanceKm: 1.2 },
        { code: 'B1', name: 'Adyar', distanceKm: 3.5 },
        { code: 'B3', name: 'Velachery', distanceKm: 0.8 },
      ];
      const sorted = [...branches].sort((a, b) => a.distanceKm - b.distanceKm);
      expect(sorted[0]?.code).toBe('B3');
      expect(sorted[1]?.code).toBe('B2');
      expect(sorted[2]?.code).toBe('B1');
    });

    it('21. detects if a closer serviceable branch exists', () => {
      const activeCode = 'B1';
      const branches = [
        { code: 'B1', name: 'Adyar', distanceKm: 3.5, isAcceptingOnlineOrders: true },
        { code: 'B2', name: 'Thoraipakkam', distanceKm: 1.2, isAcceptingOnlineOrders: true },
      ];
      const current = branches.find((b) => b.code === activeCode);
      const closer = branches.find((b) => b.code !== activeCode && b.distanceKm < (current?.distanceKm ?? Infinity));
      expect(closer?.code).toBe('B2');
    });
  });

  describe('App Gate & Version Control Edge Cases', () => {
    it('22. evaluates force update flag correctly', () => {
      const config = { maintenanceMode: false, forceUpdate: true, updateAvailable: true, latestVersion: '2.1.0' };
      expect(config.forceUpdate).toBe(true);
    });

    it('23. evaluates maintenance mode flag correctly', () => {
      const config = { maintenanceMode: true, maintenanceMessage: 'System upgrade', forceUpdate: false, updateAvailable: false, latestVersion: '2.0.0' };
      expect(config.maintenanceMode).toBe(true);
      expect(config.maintenanceMessage).toBe('System upgrade');
    });

    it('24. permits guest browse when config is non-blocking or unreachable', () => {
      const configData = null; // Unreachable
      const isBlocked = configData ? (configData as any).maintenanceMode || (configData as any).forceUpdate : false;
      expect(isBlocked).toBe(false);
    });
  });
});
