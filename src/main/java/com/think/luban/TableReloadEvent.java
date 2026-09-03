package com.think.luban;

import com.think.luban.repository.CfgRepository;
import org.springframework.context.ApplicationContext;
import org.springframework.context.event.ApplicationContextEvent;

import java.io.Serializable;

public class TableReloadEvent extends ApplicationContextEvent {
    private final String fileName;
    private final Class<?> clazz;
    private final CfgRepository<?, Serializable> repository;
    private final boolean success;
    private final String errorMessage;

    public TableReloadEvent(ApplicationContext source, String fileName, Class<?> clazz,
                            CfgRepository<?, Serializable> repository, boolean success, String errorMessage) {
        super(source);
        this.fileName = fileName;
        this.clazz = clazz;
        this.repository = repository;
        this.success = success;
        this.errorMessage = errorMessage;
    }

    public static TableReloadEvent success(ApplicationContext source, String fileName, Class<?> clazz,
                                           CfgRepository<?, Serializable> repository) {
        return new TableReloadEvent(source, fileName, clazz, repository, true, null);
    }

    public static TableReloadEvent fail(ApplicationContext source, String fileName, Class<?> clazz,
                                        CfgRepository<?, Serializable> repository, String errorMessage) {
        return new TableReloadEvent(source, fileName, clazz, repository, false, errorMessage);
    }

    public String getFileName() {
        return fileName;
    }

    public Class<?> getClazz() {
        return clazz;
    }

    public CfgRepository<?, Serializable> getRepository() {
        return repository;
    }

    public boolean isSuccess() {
        return success;
    }

    public String getErrorMessage() {
        return errorMessage;
    }
}
