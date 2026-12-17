.. _releaseProcessGovWay_dynamicAnalysis_security_byok:

Informazioni confidenziali
~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~

I test realizzati tramite il tool `JUnit <https://junit.org/junit4/>`_  verificano la gestione delle :ref:`console_informazioni_confidenziali` utilizzando differenti modalità di cifratura e decifratura e i tool a linea di comando generati dall'installer (es. :ref:`byokInstallToolVaultCli`).

La modalità di cifratura 'aws-kms' viene verificata tramite un simulatore del servizio AWS KMS.

I sorgenti sono disponibili in `tools/command_line_interfaces/govway_vault/testsuite/src/ <https://github.com/link-it/govway/tree/3.4.x/tools/command_line_interfaces/govway_vault/testsuite/src//>`_.

Evidenze disponibili in `Informazioni confidenziali <https://jenkins.link.it/govway4-testsuite/byok/html/>`_


