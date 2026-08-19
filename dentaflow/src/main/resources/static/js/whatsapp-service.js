/**
 * DentaFlow — WhatsApp Integration Service
 * Handles custom post-clinical instructions via WhatsApp.
 */
const WhatsAppService = (() => {

    /**
     * Opens the WhatsApp Instructions modal and pre-fills it with a template.
     */
    function openInstructionsModal() {
        const patientName = typeof currentPatientName !== 'undefined' ? currentPatientName : 'Patient';
        const currentUser = window.authService ? window.authService.getCurrentUser() : null;
        const senderName = currentUser && currentUser.fullName ? currentUser.fullName : 'the clinic';

        const template = `Hi ${patientName}, this is Dr. ${senderName} from Michigan Dental Clinic.\n\nFollowing your visit today, here are your instructions:\n\n- \n- \n\nPlease let us know if you have any questions.`;
        
        const el = document.getElementById('waMsgContent');
        if (el) {
            el.value = template;
            // Set cursor at the first bullet point for quick typing
            setTimeout(() => {
                el.focus();
                const pos = template.indexOf('- ') + 2;
                el.setSelectionRange(pos, pos);
            }, 200);
        }
        
        Modal.open('whatsappInstructionsModal');
    }

    /**
     * Constructs the wa.me link and redirects the user.
     */
    function sendInstructions() {
        const patientPhone = typeof currentPatientPhone !== 'undefined' ? currentPatientPhone : '';
        const msg = document.getElementById('waMsgContent').value;

        if (!patientPhone) {
            Toast.show('No phone number available for this patient.', 'error');
            return;
        }

        if (!msg.trim()) {
            Toast.show('Please enter a message before sending.', 'error');
            return;
        }

        const digits = patientPhone.replace(/\D/g, '');
        if (!digits) {
            Toast.show('Invalid phone number format.', 'error');
            return;
        }

        const waHref = `https://wa.me/${digits}?text=${encodeURIComponent(msg)}`;
        
        // Open in new tab
        window.open(waHref, '_blank');
        
        Modal.close('whatsappInstructionsModal');
        Toast.show('WhatsApp opened!', 'success');
    }

    return {
        openInstructionsModal,
        sendInstructions
    };

})();
