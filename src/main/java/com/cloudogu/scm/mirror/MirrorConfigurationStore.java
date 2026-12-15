/*
 * Copyright (c) 2020 - present Cloudogu GmbH
 *
 * This program is free software: you can redistribute it and/or modify it under
 * the terms of the GNU Affero General Public License as published by the Free
 * Software Foundation, version 3.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS
 * FOR A PARTICULAR PURPOSE. See the GNU Affero General Public License for more
 * details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program. If not, see https://www.gnu.org/licenses/.
 */

package com.cloudogu.scm.mirror;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.base.Strings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import sonia.scm.Initable;
import sonia.scm.SCMContextProvider;
import sonia.scm.repository.Repository;
import sonia.scm.repository.RepositoryManager;
import sonia.scm.repository.RepositoryPermissions;
import sonia.scm.store.ConfigurationStore;
import sonia.scm.store.ConfigurationStoreFactory;
import sonia.scm.web.security.AdministrationContext;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

import static sonia.scm.ScmConstraintViolationException.Builder.doThrow;

@Singleton
public class MirrorConfigurationStore implements Initable {

  public static final String DUMMY_PASSWORD = "_DUMMY_";
  private static final String STORE_NAME = "mirror";
  private static final Logger LOG = LoggerFactory.getLogger(MirrorConfigurationStore.class);

  private final ConfigurationStoreFactory storeFactory;
  private final ConfigurationStore<GlobalMirrorConfiguration> globalStore;
  private final MirrorScheduler scheduler;
  private final RepositoryManager repositoryManager;
  private final AdministrationContext administrationContext;
  private final MirrorSourceUrlSupport sourceUrlSupport;

  @Inject
  MirrorConfigurationStore(ConfigurationStoreFactory storeFactory, MirrorScheduler scheduler, RepositoryManager repositoryManager, AdministrationContext administrationContext, MirrorSourceUrlSupport sourceUrlSupport) {
    this.storeFactory = storeFactory;
    this.scheduler = scheduler;
    this.repositoryManager = repositoryManager;
    this.administrationContext = administrationContext;
    this.sourceUrlSupport = sourceUrlSupport;
    this.globalStore = storeFactory.withType(GlobalMirrorConfiguration.class).withName(STORE_NAME).build();
  }

  public Optional<MirrorConfiguration> getApplicableConfiguration(Repository repository) {
    final Optional<MirrorConfiguration> localConfiguration = getConfiguration(repository);
    return localConfiguration.map(it -> {
      final GlobalMirrorConfiguration globalConfiguration = getGlobalConfiguration();
      it.setHttpsOnly(globalConfiguration.isHttpsOnly());
      return applyFilterConfiguration(it, getApplicableFilterConfiguration(repository));
    });
  }

  @VisibleForTesting
  MirrorFilterConfiguration getApplicableFilterConfiguration(Repository repository) {
    final GlobalMirrorConfiguration globalConfiguration = getGlobalConfiguration();
    if (globalConfiguration.isDisableRepositoryFilterOverwrite()) {
      return globalConfiguration;
    }
    final Optional<MirrorConfiguration> localConfiguration = getConfiguration(repository);
    if (localConfiguration.isPresent() && localConfiguration.get().isOverwriteGlobalConfiguration()) {
      return localConfiguration.get();
    }
    return globalConfiguration;
  }

  public Optional<MirrorConfiguration> getConfiguration(Repository repository) {
    RepositoryPermissions.read(repository).check();
    return createConfigurationStore(repository).getOptional();
  }

  public void setFilterConfiguration(Repository repository, LocalFilterConfiguration filterConfiguration) {
    setConfiguration(repository, it -> applyLocalFilterConfiguration(it, filterConfiguration));
  }

  public void setAccessConfiguration(Repository repository, MirrorAccessConfiguration accessConfiguration) {
    setConfiguration(repository, it -> applyAccessConfiguration(repository, it, accessConfiguration));
  }

  public void updateAccessConfiguration(Repository repository, UnaryOperator<MirrorAccessConfiguration> patcher) {
    setConfiguration(repository, currentConfig -> {
      MirrorAccessConfiguration patchedConfig = patcher.apply(currentConfig);
      applyAccessConfiguration(repository, currentConfig, patchedConfig);
      currentConfig.setUsernamePasswordCredential(patchedConfig.getUsernamePasswordCredential());
      currentConfig.setCertificateCredential(patchedConfig.getCertificateCredential());

      return currentConfig;
    }, () -> {
      throw new NotConfiguredForMirrorException(repository);
    });
  }

  void setConfiguration(Repository repository, MirrorConfiguration mirrorConfiguration) {
    setConfiguration(repository, it -> {
      applyAccessConfiguration(repository, it, mirrorConfiguration);
      applyLocalFilterConfiguration(it, mirrorConfiguration);
      it.setAllBranchesProtected(mirrorConfiguration.isAllBranchesProtected());
      return it;
    }, MirrorConfiguration::new);
  }

  private synchronized void setConfiguration(Repository repository, UnaryOperator<MirrorConfiguration> applicator) {
    setConfiguration(repository, applicator, MirrorConfiguration::new);
  }

  private void setConfiguration(Repository repository, UnaryOperator<MirrorConfiguration> applicator, Supplier<MirrorConfiguration> defaultConfig) {
    MirrorPermissions.checkRepositoryMirrorPermission(repository);
    LOG.debug("setting new configuration for repository {}", repository);
    ConfigurationStore<MirrorConfiguration> store = createConfigurationStore(repository);
    MirrorConfiguration newConfiguration = applicator.apply(store.getOptional().orElseGet(defaultConfig));
    store.set(newConfiguration);
    scheduler.configured(repository, newConfiguration);
    if (newConfiguration.isActive()) {
      scheduler.schedule(repository, newConfiguration);
    } else {
      scheduler.cancel(repository);
    }
  }

  public synchronized void deleteConfiguration(Repository repository) {
    MirrorPermissions.checkRepositoryMirrorPermission(repository);
    LOG.debug("unmirror repository {}", repository);
    ConfigurationStore<MirrorConfiguration> store = createConfigurationStore(repository);
    store.delete();
    scheduler.removed(repository, true);
    scheduler.cancel(repository);
  }

  private MirrorConfiguration applyLocalFilterConfiguration(MirrorConfiguration existingConfiguration, LocalFilterConfiguration newFilterConfiguration) {
    existingConfiguration.setOverwriteGlobalConfiguration(newFilterConfiguration.isOverwriteGlobalConfiguration());
    existingConfiguration.setIgnoreLfs(newFilterConfiguration.isIgnoreLfs());
    return applyFilterConfiguration(existingConfiguration, newFilterConfiguration);
  }

  private MirrorConfiguration applyFilterConfiguration(MirrorConfiguration existingConfiguration, MirrorFilterConfiguration newFilterConfiguration) {
    existingConfiguration.setFastForwardOnly(newFilterConfiguration.isFastForwardOnly());
    existingConfiguration.setGpgVerificationType(newFilterConfiguration.getGpgVerificationType());
    existingConfiguration.setAllowedGpgKeys(newFilterConfiguration.getAllowedGpgKeys());
    existingConfiguration.setBranchesAndTagsPatterns(newFilterConfiguration.getBranchesAndTagsPatterns());
    return existingConfiguration;
  }

  private MirrorConfiguration applyAccessConfiguration(Repository repository, MirrorConfiguration existingConfiguration, MirrorAccessConfiguration newMirrorAccessConfiguration) {
    String sourceUrl = newMirrorAccessConfiguration.getUrl();
    if (getGlobalConfiguration().isHttpsOnly() && !Strings.nullToEmpty(sourceUrl).startsWith("https://")) {
      throw new InsecureConnectionNotAllowedException(repository);
    }
    updateUrl(repository, existingConfiguration, sourceUrl);
    updateUsernamePasswordCredentials(existingConfiguration, newMirrorAccessConfiguration);
    updateCertificateCredentials(existingConfiguration, newMirrorAccessConfiguration);
    existingConfiguration.setManagingUsers(newMirrorAccessConfiguration.getManagingUsers());
    existingConfiguration.setSynchronizationPeriod(newMirrorAccessConfiguration.getSynchronizationPeriod());
    if (newMirrorAccessConfiguration.getProxyConfiguration().isOverwriteGlobalConfiguration()) {
      existingConfiguration.setProxyConfiguration(newMirrorAccessConfiguration.getProxyConfiguration());
    } else {
      existingConfiguration.setProxyConfiguration(new MirrorProxyConfiguration());
    }
    return existingConfiguration;
  }

  private void updateUrl(Repository repository, MirrorConfiguration existingConfiguration, String sourceUrl) {
    if (Strings.isNullOrEmpty(existingConfiguration.getUrl())
      || (!existingConfiguration.getUrl().equals(sourceUrl) && sourceUrlSupport.isUrlModifiable(repository))) {
      doThrow()
        .violation(MirrorSourceUrl.UNSUPPORTED_MESSAGE, "url")
        .when(!Strings.isNullOrEmpty(sourceUrl) && !MirrorSourceUrl.isSupported(sourceUrl));
      existingConfiguration.setUrl(sourceUrl);
    } else {
      doThrow()
        .violation("changing source url is not supported by repository type", "url")
        .when(!existingConfiguration.getUrl().equals(sourceUrl));
    }
  }

  private void updateCertificateCredentials(MirrorConfiguration existingConfiguration, MirrorAccessConfiguration newMirrorAccessConfiguration) {
    if (newMirrorAccessConfiguration.getCertificateCredential() != null) {
      final boolean shouldUpdatePassword = !DUMMY_PASSWORD.equals(newMirrorAccessConfiguration.getCertificateCredential().getPassword());
      final boolean shouldUpdateCertificate = newMirrorAccessConfiguration.getCertificateCredential().getCertificate() != null;
      if (existingConfiguration.getCertificateCredential() == null && (shouldUpdatePassword || shouldUpdateCertificate)) {
        existingConfiguration.setCertificateCredential(new MirrorAccessConfiguration.CertificateCredential());
      }
      if (shouldUpdatePassword) {
        LOG.trace("updating password for certificate");
        existingConfiguration.getCertificateCredential().setPassword(newMirrorAccessConfiguration.getCertificateCredential().getPassword());
      }
      if (shouldUpdateCertificate) {
        LOG.trace("updating certificate");
        existingConfiguration.getCertificateCredential().setCertificate(newMirrorAccessConfiguration.getCertificateCredential().getCertificate());
      }
    } else {
      existingConfiguration.setCertificateCredential(null);
    }
  }

  private void updateUsernamePasswordCredentials(MirrorConfiguration existingConfiguration, MirrorAccessConfiguration newMirrorAccessConfiguration) {
    if (newMirrorAccessConfiguration.getUsernamePasswordCredential() != null) {
      final boolean shouldUpdatePassword = !DUMMY_PASSWORD.equals(newMirrorAccessConfiguration.getUsernamePasswordCredential().getPassword());
      if (existingConfiguration.getUsernamePasswordCredential() == null && !shouldUpdatePassword) {
        return;
      }
      if (existingConfiguration.getUsernamePasswordCredential() == null) {
        existingConfiguration.setUsernamePasswordCredential(new MirrorAccessConfiguration.UsernamePasswordCredential());
      }
      LOG.trace("updating username");
      existingConfiguration.getUsernamePasswordCredential().setUsername(newMirrorAccessConfiguration.getUsernamePasswordCredential().getUsername());
      if (shouldUpdatePassword) {
        LOG.trace("updating password for username");
        existingConfiguration.getUsernamePasswordCredential().setPassword(newMirrorAccessConfiguration.getUsernamePasswordCredential().getPassword());
      }
    } else {
      existingConfiguration.setUsernamePasswordCredential(null);
    }
  }

  public boolean hasConfiguration(String repositoryId) {
    return createConfigurationStore(repositoryId)
      .getOptional()
      .isPresent();
  }

  public boolean isReadOnly(String repositoryId) {
    return createConfigurationStore(repositoryId)
      .getOptional()
      .map(MirrorConfiguration::isAllBranchesProtected)
      .orElse(false);
  }

  public GlobalMirrorConfiguration getGlobalConfiguration() {
    return globalStore.getOptional().orElse(new GlobalMirrorConfiguration());
  }

  public void setGlobalConfiguration(GlobalMirrorConfiguration globalConfig) {
    globalStore.set(globalConfig);
  }

  @Override
  public void init(SCMContextProvider context) {
    administrationContext.runAsAdmin(() -> repositoryManager.getAll().forEach(this::init));
  }

  private void init(Repository repository) {
    getConfiguration(repository).ifPresent(configuration -> {
      scheduler.configured(repository, configuration);
      if (configuration.isActive()) {
        scheduler.scheduleNow(repository, configuration);
      }
    });
  }

  private ConfigurationStore<MirrorConfiguration> createConfigurationStore(Repository repository) {
    return createConfigurationStore(repository.getId());
  }

  private ConfigurationStore<MirrorConfiguration> createConfigurationStore(String repositoryId) {
    return storeFactory
      .withType(MirrorConfiguration.class)
      .withName(STORE_NAME)
      .forRepository(repositoryId).build();
  }
}
